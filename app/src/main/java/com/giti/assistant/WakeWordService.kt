package com.giti.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.openwakeword.OpenWakeWord

/**
 * Quiet, on-device wake-word detection. No Android SpeechRecognizer restart loop.
 * The built-in model listens for the English phrase "Alexa".
 */
class WakeWordService : Service() {
    private var detector: OpenWakeWord? = null
    private var started = false
    private val handler = Handler(Looper.getMainLooper())
    private var startupChecks = 0
    private val startupCheck = object : Runnable {
        override fun run() {
            if (!started) return
            val audioManager = getSystemService(AudioManager::class.java)
            val recording = if (Build.VERSION.SDK_INT >= 29) {
                audioManager.activeRecordingConfigurations.isNotEmpty()
            } else true
            if (recording) {
                updateNotification("המיקרופון פעיל. מילת ההפעלה הנתמכת: Alexa באנגלית.")
            } else if (++startupChecks < 8) {
                handler.postDelayed(this, 750L)
            } else {
                updateNotification("לא זוהתה הקלטת מיקרופון פעילה. בדוק הרשאת מיקרופון ומתג פרטיות מיקרופון.")
                stopListening()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }
    // The library can silently exit its worker thread when AudioRecord or ONNX startup fails.
    // Watch the actual worker, not only Android's microphone indicator.
    private val workerWatchdog = object : Runnable {
        override fun run() {
            if (!started) return
            val workerAlive = Thread.getAllStackTraces().keys.any {
                it.name == "OpenWakeWord" && it.isAlive
            }
            if (!workerAlive) {
                Log.e("GitiWake", "OpenWakeWord worker stopped unexpectedly")
                updateNotification("מנוע Alexa נעצר ולא מזהה פקודות. בדוק הרשאות מיקרופון והפעל האזנה מחדש.")
                stopListening()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            handler.postDelayed(this, 3000L)
        }
    }

    private var lastScore = 0f

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("אלקסה מאזינה")
            .setContentText("האזנה מקומית פעילה. אמור בקול ברור: Alexa. לחץ לפתיחה או לעצירה.")
            .setContentIntent(PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_WAKE, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "עצירת האזנה", stopIntent)
            .build()
        startForeground(NOTIFICATION_ID, notification)

        if (started) return START_STICKY
        try {
            detector = OpenWakeWord.Builder(this)
                .setModel(OpenWakeWord.BuiltInModel.ALEXA)
                // Slightly more sensitive for normal speaking distance from the phone.
                .setThreshold(0.40f)
                .setDebounceMs(1800L)
                .build()
            // Set active before starting, so an immediate callback is not discarded.
            started = true
            detector?.start { score ->
                lastScore = score
                Log.i("GitiWake", "Wake phrase detected; score=$score")
                handler.post { wakeGiti() }
            }
            // Diagnostic: confirm Android exposes an active microphone recording.
            startupChecks = 0
            handler.removeCallbacks(startupCheck)
            handler.postDelayed(startupCheck, 1200L)
            handler.removeCallbacks(workerWatchdog)
            handler.postDelayed(workerWatchdog, 12000L)
        } catch (e: SecurityException) {
            updateNotification("אין הרשאת מיקרופון. אשר הרשאה לאלקסה והפעל שוב.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        } catch (e: Exception) {
            updateNotification("שגיאה בהפעלת זיהוי: " + (e.message ?: "לא ידועה"))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun updateNotification(message: String) {
        // Android may block launching an Activity directly from a background microphone
        // service. Keep a user-tappable notification as the reliable handoff to the
        // foreground conversation screen.
        val openAssistant = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_WAKE, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 4, openAssistant,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("אלקסה – זוהתה מילת ההפעלה")
            .setContentText("$message לחץ כאן כדי לדבר עם אלקסה.")
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID + 1, notification)
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "האזנה של אלקסה", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun wakeGiti() {
        if (!started) return
        updateNotification("זיהיתי את מילת ההפעלה (ציון ${"%.2f".format(lastScore)}). פותחת את אלקסה… אם לא נפתחה, לחץ על ההתראה.")
        stopListening()
        val open = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_WAKE, true)
        }
        try { startActivity(open) } catch (e: Exception) {
            updateNotification("זוהתה מילת ההפעלה, אבל אנדרואיד חסם פתיחה אוטומטית. לחץ על ההתראה כדי לדבר עם אלקסה.")
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopListening() {
        handler.removeCallbacks(startupCheck)
        handler.removeCallbacks(workerWatchdog)
        started = false
        try { detector?.stop() } catch (_: Exception) {}
        try { detector?.release() } catch (_: Exception) {}
        detector = null
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.giti.assistant.STOP_WAKE"
        const val EXTRA_WAKE = "giti_wake_triggered"
        private const val CHANNEL_ID = "giti_wake_channel"
        private const val NOTIFICATION_ID = 801
    }
}
