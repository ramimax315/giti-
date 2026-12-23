package com.giti.assistant

import android.content.Context
import android.os.StatFs
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * On-device assistant engine. The model is downloaded only after the user taps
 * the download button; it is never packaged inside the APK.
 */
class LocalAiEngine(
    context: Context,
    private val onStatus: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val modelFile = File(appContext.filesDir, "gemma-4-E2B-it.litertlm")
    @Volatile private var ready = false
    @Volatile private var preparing = false
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    fun isReady(): Boolean = ready

    fun prepare() {
        if (ready || preparing) return
        preparing = true
        executor.execute {
            try {
                val storage = StatFs(appContext.filesDir.absolutePath)
                val freeBytes = storage.availableBytes
                if ((!modelFile.exists() || modelFile.length() < EXPECTED_BYTES) && freeBytes < MIN_FREE_BYTES) {
                    throw IllegalStateException("אין מספיק מקום פנוי. צריך לפחות 3GB פנויים להורדה ולהפעלה.")
                }
                if (!modelFile.exists() || modelFile.length() < EXPECTED_BYTES) {
                    downloadModel()
                }
                onStatus("המודל ירד. גיטי טוענת אותו לזיכרון…")
                var candidate = Engine(
                    EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = Backend.GPU(),
                        cacheDir = appContext.cacheDir.absolutePath
                    )
                )
                try {
                    candidate.initialize()
                } catch (gpuError: Exception) {
                    onStatus("ההאצה הגרפית לא זמינה במכשיר. מנסה להפעיל את גיטי במעבד הרגיל…")
                    candidate = Engine(
                        EngineConfig(
                            modelPath = modelFile.absolutePath,
                            backend = Backend.CPU(),
                            cacheDir = appContext.cacheDir.absolutePath
                        )
                    )
                    candidate.initialize()
                }
                engine = candidate
                val chat = candidate.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "את גיטי, עוזרת אישית חכמה בעברית. דברי בעברית טבעית, קצרה, נעימה וקצת הומוריסטית, עם ניחוח חסידי-אשכנזי משועשע ועדין. הביני הקשר וכוונה. אם חסר פרט חשוב שאלי שאלה אחת. אל תטעני שביצעת פעולות בטלפון או בבית החכם אם לא בוצעו בפועל. כרגע את מנהלת שיחה בלבד."
                        ),
                    )
                )
                conversation = chat
                ready = true
                onStatus("גיטי מוכנה לעבודה מקומית, גם בלי אינטרנט.")
            } catch (error: Exception) {
                ready = false
                try { conversation?.close() } catch (_: Exception) {}
                conversation = null
                try { engine?.close() } catch (_: Exception) {}
                engine = null
                onStatus("הפעלת המודל המקומי נכשלה: ${error.message ?: "שגיאה לא ידועה"}.")
            } finally {
                preparing = false
            }
        }
    }

    private fun downloadModel() {
        val partial = File(appContext.filesDir, "gemma-4-E2B-it.litertlm.part")
        onStatus("מורידה מודל מקומי (כ־2.6GB). אם ההורדה תיעצר, אפשר להמשיך מאותה נקודה…")

        var downloaded = if (partial.exists()) partial.length() else 0L
        if (downloaded > EXPECTED_BYTES) {
            partial.delete()
            downloaded = 0L
        }

        var connection: HttpURLConnection? = null
        try {
            // A stale/invalid partial offset can make the host return HTTP 416.
            // In that case discard the partial file and retry once from byte zero.
            var retriedFromZero = false
            while (true) {
                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 120000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Giti-Android")
                    if (downloaded > 0L) setRequestProperty("Range", "bytes=$downloaded-")
                }

                val status = connection.responseCode
                if (status == 416 && downloaded > 0L && !retriedFromZero) {
                    connection.disconnect()
                    connection = null
                    if (!partial.delete() && partial.exists()) {
                        throw IllegalStateException("השרת החזיר 416 ולא ניתן לאפס את קובץ ההורדה החלקי.")
                    }
                    downloaded = 0L
                    retriedFromZero = true
                    onStatus("ההמשך הקודם של ההורדה אינו תקין. מתחילה הורדה מחדש…")
                    continue
                }

                val append = downloaded > 0L && status == HttpURLConnection.HTTP_PARTIAL
                if (status != HttpURLConnection.HTTP_OK && !append) {
                    throw IllegalStateException("שרת ההורדה החזיר $status")
                }
                if (!append) downloaded = 0L

                val contentRange = connection.getHeaderField("Content-Range")
                if (append && contentRange != null) {
                    val rangeStart = Regex("^bytes (\\d+)-").find(contentRange)?.groupValues?.get(1)?.toLongOrNull()
                    if (rangeStart != null && rangeStart != downloaded) {
                        connection.disconnect()
                        connection = null
                        if (!partial.delete() && partial.exists()) {
                            throw IllegalStateException("מיקום ההמשך שקיבלנו מהשרת אינו תואם לקובץ החלקי.")
                        }
                        downloaded = 0L
                        if (retriedFromZero) throw IllegalStateException("שרת ההורדה החזיר טווח נתונים לא תקין.")
                        retriedFromZero = true
                        continue
                    }
                }

                val rangeTotal = contentRange?.substringAfterLast("/")?.toLongOrNull()
                val responseLength = connection.contentLengthLong.takeIf { it > 0L } ?: 0L
                val total = rangeTotal ?: if (append && responseLength > 0L) downloaded + responseLength else EXPECTED_BYTES

                connection.inputStream.use { input ->
                    FileOutputStream(partial, append).buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var count: Int
                        var lastPercent = -1
                        while (input.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                            downloaded += count.toLong()
                            val percent = ((downloaded * 100L) / total.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onStatus("מורידה את המודל של גיטי… $percent%")
                            }
                        }
                    }
                }
                break
            }

            if (partial.length() != EXPECTED_BYTES) {
                throw IllegalStateException(
                    "ההורדה נעצרה באמצע (${partial.length()} מתוך $EXPECTED_BYTES בתים). אפשר ללחוץ שוב ולהמשיך."
                )
            }
            if (modelFile.exists() && !modelFile.delete()) {
                throw IllegalStateException("לא ניתן להחליף את קובץ המודל הקודם.")
            }
            if (!partial.renameTo(modelFile)) {
                throw IllegalStateException("לא ניתן לשמור את קובץ המודל.")
            }
        } finally {
            connection?.disconnect()
            // Keep the partial file after network errors/timeouts so the next attempt
            // can resume with an HTTP Range request.
        }
    }

    fun send(message: String, callback: (Result<String>) -> Unit) {
        executor.execute {
            try {
                val activeConversation = conversation
                    ?: throw IllegalStateException("צריך להוריד ולהפעיל קודם את המודל המקומי.")
                val answer = activeConversation.sendMessage(message).toString().trim()
                callback(Result.success(answer))
            } catch (error: Exception) {
                callback(Result.failure(error))
            }
        }
    }

    fun close() {
        executor.execute {
            ready = false
            try { conversation?.close() } catch (_: Exception) {}
            conversation = null
            try { engine?.close() } catch (_: Exception) {}
            engine = null
        }
        executor.shutdown()
    }

    companion object {
        private const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        private const val EXPECTED_BYTES = 2_583_085_056L
        private const val MIN_FREE_BYTES = 3_221_225_472L
    }
}
