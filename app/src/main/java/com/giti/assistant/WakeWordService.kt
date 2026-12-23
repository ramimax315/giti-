package com.giti.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.openwakeword.OpenWakeWord

/**
 * Quiet, on-device wake-word detection. No Android SpeechRecognizer restart loop.
 * The built-in model listens for the English phrase "Hey Jarvis".
 */
class WakeWordService : Service() {
    private var detector: OpenWakeWord? = null
    private var started = false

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
            .setContentTitle("גיטי מאזינה")
            .setContentText("האזנה מקומית פעילה. אמור: Hey Jarvis. לחץ לעצירה.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "עצירת האזנה", stopIntent)
            .build()
        startForeground(NOTIFICATION_ID, notification)

        if (started) return START_STICKY
        try {
            detector = OpenWakeWord.Builder(this)
                .setModel(OpenWakeWord.BuiltInModel.HEY_JARVIS)
                // Slightly more sensitive for normal speaking distance from the phone.
                .setThreshold(0.30f)
                .setDebounceMs(1800L)
                .build()
            // Set active before starting, so an immediate callback is not discarded.
            started = true
            detector?.start {
                wakeGiti()
            }
        } catch (e: SecurityException) {
            updateNotification("אין הרשאת מיקרופון. אשר הרשאה לגיטי והפעל שוב.")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        } catch (e: Exception) {
            updateNotification("שגיאה בהפעלת זיהוי מילת ההפעלה: " + (e.message ?: "לא ידועה"))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun updateNotification(message: String) {
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("גיטי לא הצליחה להתחיל להאזין")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID + 1, notification)
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "האזנה של גיטי", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun wakeGiti() {
        if (!started) return
        stopListening()
        val open = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_WAKE, true)
        }
        try { startActivity(open) } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopListening() {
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
