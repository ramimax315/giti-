package com.giti.assistant

import android.app.Activity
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

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private lateinit var command: EditText
    private val prefs by lazy { getSharedPreferences("giti", MODE_PRIVATE) }
    private val speechRequest = 41
    private val micRequest = 42

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            setPadding(26, 32, 26, 24)
            setBackgroundColor(0xFFF5F2EC.toInt())
        }
        page.addView(TextView(this).apply {
            text = "גיטי"; textSize = 36f; gravity = 17; setTextColor(0xFF342B25.toInt())
        })
        status = TextView(this).apply {
            text = "גיטי מוכנה"; textSize = 17f; gravity = 17
            setPadding(4, 20, 4, 20); setTextColor(0xFF4D443D.toInt())
        }
        command = EditText(this).apply { hint = "כתבו פקודה לגיטי"; textSize = 18f }
        page.addView(status)
        page.addView(button("</> קוד המשך – שמירה והעתקה") { showHandoffCode() })
        page.addView(command)
        page.addView(button("בצעי פקודה") { runCommand(command.text.toString()) })
        page.addView(button("🎙 דברו עם גיטי") { listen() })
        page.addView(button("פתחי Waze") { openWaze("") })
        page.addView(button("פתחי Smart Life") { openApp("com.tuya.smartlife", "Smart Life") })
        page.addView(button("פתחי EWPE Smart") { openApp("com.gree.ewpesmart", "EWPE Smart") })
        page.addView(button("חיוג") { dialDialog() })
        page.addView(button("הכנת הודעה") { smsDialog() })
        page.addView(TextView(this).apply {
            text = prefs.getString("last", "הפעולות האחרונות יופיעו כאן") ?: ""
            textSize = 14f; setPadding(6, 20, 6, 6)
        })
        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun showHandoffCode() {
        val handoff = """
=== GITI PROJECT HANDOFF ===
Project: גיטי – Android assistant
Project version: 0.1.0
Package: com.giti.assistant
Implemented: Hebrew RTL interface, text commands, speech recognition request, Android text-to-speech, Waze launch, Smart Life launch, EWPE Smart launch, dialer, SMS draft with user confirmation, timer, local last-status storage.
Requirements: Hebrew female humorous Hasidic-style voice; wake phrase "היי גיטי"; natural AI conversation; Android actions; Waze; Smart Life; GREE EWPE; SpotifyWeb (package unknown); reminders; one final APK.
Not implemented: always-on wake word/background microphone service; AI backend; real smart-home device control; direct GREE control; SpotifyWeb identification; persistent reminders; signed release APK.
Important: Smart Life and EWPE buttons only open their apps; they do not control devices directly. Do not store passwords or API keys in source.
Next: continue native Android development, investigate authorized integrations, build and test APK.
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
        if (result == TextToSpeech.SUCCESS) tts.setLanguage(Locale("he", "IL"))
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
        when {
            s.isBlank() -> reply("נו שוין, לא קיבלתי פקודה.")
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
            else -> reply("קיבלתי: $s. הפקודה הזאת עדיין לא חוברה.")
        }
        command.setText("")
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
        prefs.edit().putString("last", text).apply()
        if (::tts.isInitialized) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "giti")
    }

    override fun onDestroy() {
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}