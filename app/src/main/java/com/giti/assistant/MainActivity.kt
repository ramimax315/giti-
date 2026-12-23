package com.giti.assistant

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.app.AlertDialog
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.*
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private lateinit var command: EditText
    private val prefs by lazy { getSharedPreferences("giti", MODE_PRIVATE) }
    private val speechRequest = 41
    private val micRequest = 42
    private val network = Executors.newSingleThreadExecutor()
    private val conversation = mutableListOf<JSONObject>()
    private val gitiEndpoint = "https://giti-api-production.up.railway.app/api/giti-chat"

    private lateinit var history: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.rgb(10, 14, 29))
            setPadding(20, 24, 20, 20)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(2, 4, 2, 24)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(12, 22, 12, 22)
        }
        val orb = TextView(this).apply {
            text = "ג"; textSize = 34f; gravity = android.view.Gravity.CENTER
            setTextColor(Color.rgb(12, 18, 35))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(113, 220, 224))
                setStroke(3, Color.rgb(180, 245, 248))
            }
            layoutParams = LinearLayout.LayoutParams(76, 76).apply { bottomMargin = 12 }
        }
        header.addView(orb)
        header.addView(TextView(this).apply {
            text = "גיטי"; textSize = 32f; setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
        })
        header.addView(TextView(this).apply {
            text = "העוזרת האישית שלך · גרסה 0.4"; textSize = 13f
            setTextColor(Color.rgb(151, 166, 195)); gravity = android.view.Gravity.CENTER
        })
        status = TextView(this).apply {
            text = "גיטי מוכנה. נו, מה עושים היום?"; textSize = 15f
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.rgb(128, 235, 211)); setPadding(14, 15, 14, 15)
            background = panelBackground()
        }
        content.addView(header)
        content.addView(status, fullWidth())
        content.addView(sectionTitle("השיחה שלנו"))
        history = TextView(this).apply {
            textSize = 15f; setTextColor(Color.rgb(235, 241, 255))
            setPadding(16, 16, 16, 16); minHeight = 150
            text = prefs.getString("history", "גיטי: שלום! אני כאן.\n") ?: ""
            background = panelBackground()
        }
        content.addView(history, fullWidth())
        content.addView(sectionTitle("כתבו לי או דברו איתי"))
        command = EditText(this).apply {
            hint = "מה תרצה שגיטי תעשה?"; textSize = 17f
            setTextColor(Color.WHITE); setHintTextColor(Color.rgb(133, 148, 177))
            setSingleLine(false); setPadding(16, 14, 16, 14)
            background = GradientDrawable().apply {
                setColor(Color.rgb(18, 26, 47)); cornerRadius = 22f
                setStroke(1, Color.rgb(56, 75, 112))
            }
        }
        content.addView(command, fullWidth())
        content.addView(button("שליחה לגיטי", Color.rgb(76, 157, 170)) { runCommand(command.text.toString()) })
        content.addView(button("🎙️ דברו עם גיטי", Color.rgb(39, 65, 95)) { listen() })
        content.addView(sectionTitle("קיצורי דרך"))
        content.addView(button("🧭 פתיחת Waze", Color.rgb(29, 43, 69)) { openWaze("") })
        content.addView(button("🏠 פתיחת Smart Life", Color.rgb(29, 43, 69)) { openApp("com.tuya.smartlife", "Smart Life") })
        content.addView(button("❄️ פתיחת EWPE Smart", Color.rgb(29, 43, 69)) { openApp("com.gree.ewpesmart", "EWPE Smart") })
        content.addView(button("📞 חיוג", Color.rgb(29, 43, 69)) { dialDialog() })
        content.addView(button("✉️ הכנת הודעה", Color.rgb(29, 43, 69)) { smsDialog() })
        content.addView(button("⏱️ טיימר 5 דקות", Color.rgb(29, 43, 69)) {
            command.setText("טיימר 5 דקות"); runCommand(command.text.toString())
        })
        content.addView(button("🧹 ניקוי היסטוריית שיחה", Color.rgb(57, 39, 55)) {
            history.text = ""; prefs.edit().remove("history").apply()
            reply("היסטוריית השיחה נוקתה.")
        })
        content.addView(button("העתקת קוד המשך", Color.rgb(29, 43, 69)) { showHandoffCode() })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun fullWidth() = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 }
    private fun panelBackground() = GradientDrawable().apply {
        setColor(Color.rgb(22, 31, 54)); cornerRadius = 24f
        setStroke(1, Color.rgb(48, 65, 96))
    }
    private fun sectionTitle(label: String) = TextView(this).apply {
        text = label; textSize = 16f; setTextColor(Color.rgb(117, 221, 226))
        setPadding(4, 20, 4, 10)
    }
    private fun button(label: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 15f; setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(color); cornerRadius = 20f }
        setPadding(12, 7, 12, 7); setOnClickListener { action() }
        layoutParams = fullWidth()
    }
    private fun addMessage(speaker: String, message: String) {
        val updated = (history.text.toString() + "$speaker: $message\n").takeLast(7000)
        history.text = updated
        prefs.edit().putString("history", updated).apply()
    }

    private fun showHandoffCode() {
        val handoff = """
=== GITI PROJECT HANDOFF ===
Project: גיטי – Android assistant
Project version: 0.4.0
Package: com.giti.assistant
Implemented in this build: Hebrew RTL Android interface; typed commands; speech recognition through Android; Hebrew Android TTS with adjusted rate/pitch; AI chat request to the configured Railway endpoint; Waze, Smart Life, EWPE Smart, timer, dialer and SMS draft actions; local chat history.
Product requirements: assistant name גיטי; wake phrase "היי גיטי"; feminine Hebrew voice with humorous exaggerated Ashkenazi-Hasidic character; natural contextual conversation; safe Android actions with user confirmation for calls/messages.
Not implemented: always-on wake phrase/background microphone service; direct Smart Life/Tuya or GREE device control; SpotifyWeb identification; persistent reminders; signed release APK.
Important: Smart Life and EWPE buttons only open their apps; they do not control devices directly. Hebrew voice quality depends on the Hebrew TTS voice installed on the Android device. Do not store passwords or API keys in source.
Next: test the new APK on-device, verify AI endpoint responses, then implement structured Android actions and authorized smart-home integrations.
=== END GITI PROJECT HANDOFF ===
        """.trimIndent()
        val text = TextView(this).apply {
            this.text = handoff
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(24, 16, 24, 16)
            textDirection = android.view.View.TEXT_DIRECTION_LTR
        }
        val scroll = ScrollView(this).apply { addView(text) }
        AlertDialog.Builder(this)
            .setTitle("קוד המשך של גיטי")
            .setView(scroll)
            .setPositiveButton("העתקת הקוד") { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Giti project handoff", handoff))
                reply("קוד ההמשך הועתק. אפשר להדביק אותו בשיחה הבאה.")
            }
            .setNegativeButton("סגירה", null)
            .show()
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val languageResult = tts.setLanguage(Locale("he", "IL"))
            // Slightly quicker, more expressive delivery; the actual Hebrew voice depends on the device TTS engine.
            tts.setSpeechRate(1.04f)
            tts.setPitch(1.08f)
            if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                runOnUiThread { status.text = "כדי שגיטי תדבר בעברית, צריך להתקין קול עברי בהגדרות המכשיר." }
            }
        }
    }

    private fun listen() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), micRequest); return
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "מה תרצה שגיטי תעשה?")
        }
        try { startActivityForResult(i, speechRequest) } catch (_: Exception) { reply("אין כרגע שירות זיהוי דיבור זמין במכשיר.") }
    }

    @Deprecated("Android compatibility callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == speechRequest && resultCode == RESULT_OK) {
            val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            command.setText(heard); runCommand(heard)
        }
    }

    private fun runCommand(raw: String) {
        val s = raw.trim()
        val lower = s.lowercase(Locale("he", "IL"))
        if (s.isBlank()) { reply("נו שוין, לא קיבלתי פקודה."); return }
        addMessage("אתה", s)
        when {
            lower.contains("waze") || s.contains("ווייז") -> {
                val dest = s.replace(Regex("(?i)waze|ווייז|תפתחי|פתחי|תפתח|פתח|נווטי|נווט|לבית|לעבודה"), "").trim()
                openWaze(dest)
            }
            lower.contains("smart life") || s.contains("סמארט לייף") -> openApp("com.tuya.smartlife", "Smart Life")
            lower.contains("ewpe") || s.contains("מזגן") -> openApp("com.gree.ewpesmart", "EWPE Smart")
            s.contains("טיימר") -> {
                val minutes = Regex("(\\d+)").find(s)?.value?.toIntOrNull()
                if (minutes == null) reply("תגידו למשל: טיימר 10 דקות.")
                else try {
                    startActivity(Intent(android.provider.AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(android.provider.AlarmClock.EXTRA_LENGTH, minutes * 60)
                        putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "גיטי")
                    }); reply("פותחת טיימר ל $minutes דקות.")
                } catch (_: Exception) { reply("לא הצלחתי לפתוח את השעון.") }
            }
            lower.contains("spotify") || s.contains("ספוטיפיי") -> reply("עוד צריך לזהות את אפליקציית SpotifyWeb המדויקת.")
            s.contains("חייג") || s.contains("תתקשר") -> dialDialog()
            s.contains("הודעה") || s.contains("סמס") -> smsDialog()
            else -> askGiti(s)
        }
        command.setText("")
    }

    private fun askGiti(userText: String) {
        status.text = "גיטי חושבת רגע…"
        conversation.add(JSONObject().put("role", "user").put("content", userText))
        while (conversation.size > 12) conversation.removeAt(0)
        val payload = JSONArray()
        conversation.forEach { payload.put(it) }
        network.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(gitiEndpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 35000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                val body = JSONObject().put("messages", payload).toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val serverError = try { JSONObject(responseText).optString("error") } catch (_: Exception) { "" }
                    val message = if (serverError.isNotBlank()) serverError else when (code) {
                        429 -> "יש עומס או שמכסת ה‑API הסתיימה. צריך לבדוק את מכסת השימוש בחשבון OpenAI API."
                        401, 403 -> "השרת לא מצליח לאמת את מפתח ה‑API או שאין לחשבון הרשאה."
                        404 -> "כתובת השירות או המודל שהוגדרו אינם נמצאים."
                        else -> "שירות גיטי החזיר שגיאה ($code)."
                    }
                    throw IllegalStateException(message)
                }
                val answer = JSONObject(responseText).optString("reply").trim()
                if (answer.isBlank()) throw IllegalStateException("Empty reply")
                runOnUiThread {
                    conversation.add(JSONObject().put("role", "assistant").put("content", answer))
                    while (conversation.size > 12) conversation.removeAt(0)
                    reply(answer)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    val detail = error.message?.takeIf { it.isNotBlank() }
                        ?: "לא הצלחתי להתחבר לשירות כרגע. בדוק את חיבור האינטרנט."
                    reply("גיטי: $detail")
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun openWaze(destination: String) {
        val uri = Uri.parse("https://waze.com/ul?q=${Uri.encode(destination)}&navigate=yes")
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)); reply("פותחת Waze.") }
        catch (_: Exception) { reply("לא הצלחתי לפתוח את Waze.") }
    }

    private fun openApp(pkg: String, name: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) reply("$name לא נמצאה מותקנת.")
        else { startActivity(launch); reply("פותחת את $name.") }
    }

    private fun dialDialog() {
        val number = EditText(this).apply { hint = "מספר טלפון"; inputType = 3 }
        AlertDialog.Builder(this).setTitle("חיוג").setMessage("גיטי תפתח את מסך החיוג, בלי לחייג אוטומטית.")
            .setView(number).setNegativeButton("ביטול", null)
            .setPositiveButton("פתיחת חיוג") { _, _ ->
                if (number.text.isNotBlank()) startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${number.text}")))
            }.show()
    }

    private fun smsDialog() {
        val number = EditText(this).apply { hint = "מספר טלפון"; inputType = 3 }
        val body = EditText(this).apply { hint = "תוכן ההודעה" }
        val box = LinearLayout(this).apply { orientation = 1; setPadding(24, 8, 24, 0); addView(number); addView(body) }
        AlertDialog.Builder(this).setTitle("הכנת הודעה")
            .setMessage("ההודעה תיפתח לבדיקה; השליחה רק באישור שלך.")
            .setView(box).setNegativeButton("ביטול", null)
            .setPositiveButton("פתיחת הודעה") { _, _ ->
                startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${number.text}")).putExtra("sms_body", body.text.toString()))
            }.show()
    }

    private fun reply(text: String) {
        status.text = text
        addMessage("גיטי", text)
        prefs.edit().putString("last", text).apply()
        if (::tts.isInitialized) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "giti")
    }

    override fun onDestroy() {
        network.shutdownNow()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}