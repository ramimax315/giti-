package com.giti.assistant

import android.app.Activity
import android.app.SearchManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.app.AlertDialog
import android.content.Intent
import android.provider.ContactsContract
import android.Manifest
import android.content.pm.PackageManager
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
    private val contactsRequest = 43
    private val callRequest = 44
    private var pendingCallNumber: String? = null
    private lateinit var localAi: LocalAiEngine

    private lateinit var history: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        localAi = LocalAiEngine(this) { message -> runOnUiThread { status.text = message } }
        window.statusBarColor = Color.rgb(8, 13, 29)
        window.navigationBarColor = Color.rgb(8, 13, 29)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(12, 20, 42), Color.rgb(7, 11, 24))
            )
            setPadding(18, 18, 18, 16)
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
            text = "ג י ט י"; textSize = 32f; setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
        })
        header.addView(TextView(this).apply {
            text = "העוזרת האישית שלך · 0.11"; textSize = 13f
            setTextColor(Color.rgb(151, 166, 195)); gravity = android.view.Gravity.CENTER
        })
        status = TextView(this).apply {
            text = "●  גיטי מחוברת ומוכנה"; textSize = 15f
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
        content.addView(button("⬇️ הורדת המוח המקומי של גיטי (כ־2.6GB)", Color.rgb(55, 104, 90)) { prepareLocalAi() })
        content.addView(button("🎙️ דברו עם גיטי", Color.rgb(39, 65, 95)) { listen() })
        content.addView(button("🎧 הפעלת האזנה ברקע – Hey Jarvis", Color.rgb(38, 112, 93)) { startWakeListening() })
        content.addView(button("⏹️ כיבוי האזנה ברקע", Color.rgb(95, 55, 60)) { stopWakeListening() })
        content.addView(sectionTitle("הגדרות וחיבורים"))
        content.addView(button("🎵 בחירת אפליקציית מוזיקה", Color.rgb(43, 76, 103)) { chooseMusicApp() })
        content.addView(button("🔐 הפעלת שליטה במכשיר (הרשאת נגישות)", Color.rgb(55, 92, 112)) {
            try { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (_: Exception) { reply("לא הצלחתי לפתוח את הגדרות הנגישות.") }
        })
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
        if (intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE, false) == true) {
            intent.removeExtra(WakeWordService.EXTRA_WAKE)
            status.postDelayed({ reply("שומעת"); status.postDelayed({ listen() }, 1300) }, 700)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE, false) == true) {
            intent.removeExtra(WakeWordService.EXTRA_WAKE)
            status.postDelayed({ reply("שומעת"); status.postDelayed({ listen() }, 1300) }, 500)
        }
    }

    private fun startWakeListening() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), micRequest)
            return
        }
        try {
            val service = Intent(this, WakeWordService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            status.text = "מפעילה זיהוי מקומי. אמור: Hey Jarvis."
        } catch (e: Exception) {
            status.text = "לא הצלחתי להפעיל האזנה: ${e.message}"
        }
    }

    private fun stopWakeListening() {
        stopService(Intent(this, WakeWordService::class.java))
        status.text = "ההאזנה ברקע כבויה."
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
        background = GradientDrawable().apply { setColor(color); cornerRadius = 24f }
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
Project version: 0.5.0
Package: com.giti.assistant
Implemented in this build: Hebrew RTL Android interface; typed commands; speech recognition through Android; Hebrew Android TTS with adjusted rate/pitch; on-device AI chat through LiteRT-LM and a user-downloaded Gemma model; Waze, Smart Life, EWPE Smart, timer, dialer and SMS draft actions; local chat history.
Product requirements: assistant name גיטי; wake phrase "היי גיטי"; feminine Hebrew voice with humorous exaggerated Ashkenazi-Hasidic character; natural contextual conversation; safe Android actions with user confirmation for calls/messages.
Not implemented: always-on wake phrase/background microphone service; direct Smart Life/Tuya or GREE device control; SpotifyWeb identification; persistent reminders; signed release APK.
Important: Smart Life and EWPE buttons only open their apps; they do not control devices directly. Hebrew voice quality depends on the Hebrew TTS voice installed on the Android device. Do not store passwords or API keys in source.
Next: install and test the APK, download the local model on Wi-Fi, then implement structured Android actions and authorized smart-home integrations.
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
            // Faster, more natural delivery; Hebrew voice quality still depends on the device TTS engine.
            tts.setSpeechRate(1.18f)
            tts.setPitch(1.02f)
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
            lower.contains("waze") || s.contains("ווייז") || s.contains("קחי אותי") || s.contains("קח אותי") || s.contains("נווטי ל") -> {
                val dest = s.replace(Regex("(?i)waze|ווייז|תפתחי|פתחי|תפתח|פתח|קחי אותי|קח אותי|נווטי|נווט|לכתובת"), "").replace(Regex("^\\s*(אל|ל)\\s*"), "").trim()
                openWaze(dest)
            }
            (lower.contains("smart life") || s.contains("סמארט לייף")) &&
                (s.contains("תדליק") || s.contains("תפעיל") || s.contains("תכבה") || s.contains("כבה") || s.contains("הדלק")) ->
                controlSmartApp("com.tuya.smartlife", "Smart Life", s)
            (lower.contains("ewpe") || s.contains("מזגן")) &&
                (s.contains("תדליק") || s.contains("תפעיל") || s.contains("תכבה") || s.contains("כבה") || s.contains("הדלק")) ->
                controlSmartApp("com.gree.ewpesmart", "EWPE Smart", s)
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
            isMusicRequest(s) -> playMusic(s)
            (s.contains("חייג") || s.contains("תתקשר")) -> handleContactCall(s)
            s.contains("הודעה") || s.contains("סמס") -> smsDialog()
            else -> askGiti(s)
        }
        command.setText("")
    }

    private fun prepareLocalAi() {
        if (localAi.isReady()) {
            reply("המודל המקומי כבר מוכן. אפשר לדבר איתי גם בלי אינטרנט.")
            return
        }
        status.text = "מתחילה הכנה של גיטי המקומית…"
        localAi.prepare()
    }

    private fun askGiti(userText: String) {
        if (!localAi.isReady()) {
            reply("כדי לדבר איתי בחינם וללא שרת חיצוני, צריך ללחוץ קודם על הורדת המוח המקומי. ההורדה היא בערך 2.6GB ודורשת Wi-Fi ומקום פנוי.")
            return
        }
        status.text = "גיטי חושבת במכשיר…"
        localAi.send(userText) { result ->
            runOnUiThread {
                result.onSuccess { answer -> reply(answer) }
                    .onFailure { error ->
                        reply("המודל המקומי נתקל בבעיה: ${error.message ?: "שגיאה לא ידועה"}")
                    }
            }
        }
    }


    private fun isMusicRequest(text: String): Boolean {
        val t = text.lowercase(Locale("he", "IL"))
        return listOf("תשמיעי", "תשמיע", "תנגני", "נגן לי", "תפעילי שיר", "השיר", "שיר של").any { t.contains(it) }
    }

    private fun chooseMusicApp() {
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        if (apps.isEmpty()) { reply("לא מצאתי אפליקציות שאפשר לבחור."); return }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setTitle("בחר אפליקציית מוזיקה")
            .setItems(labels) { _, which ->
                val selected = apps[which]
                prefs.edit().putString("music_package", selected.activityInfo.packageName).putString("music_label", labels[which]).apply()
                reply("בחרת את ${labels[which]} כנגן המוזיקה של גיטי.")
            }.setNegativeButton("ביטול", null).show()
    }

    private fun playMusic(commandText: String) {
        val pkg = prefs.getString("music_package", null)
        val label = prefs.getString("music_label", "נגן המוזיקה שבחרת") ?: "נגן המוזיקה שבחרת"
        if (pkg.isNullOrBlank()) { reply("קודם בחר אפליקציית מוזיקה בכפתור בחירת אפליקציית מוזיקה."); return }
        val query = commandText.replace(Regex("(?i)גיטי|תשמיעי לי|תשמיעי|תשמיע|תנגני לי|תנגני|נגן לי|תפעילי לי|תפעילי|תפעיל|שימי לי|שימי|תנגן"), "").trim()
        if (query.isBlank()) { reply("איזה שיר להשמיע?"); return }
        try {
            val custom = Intent("com.giti.assistant.action.PLAY_MUSIC").setPackage(pkg).putExtra("track", query).putExtra("query", query)
            val generic = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg)
                .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra("query", query).putExtra(android.app.SearchManager.QUERY, query)
            when {
                packageManager.resolveActivity(custom, 0) != null -> startActivity(custom)
                packageManager.resolveActivity(generic, 0) != null -> startActivity(generic)
                else -> {
                    val launch = packageManager.getLaunchIntentForPackage(pkg) ?: throw IllegalStateException("האפליקציה לא זמינה")
                    startActivity(launch)
                    reply("פתחתי את $label. להפעלה ישירה, האפליקציה צריכה לתמוך בפעולת PLAY_MUSIC של גיטי.")
                    return
                }
            }
            reply("מבקשת מ-$label להשמיע: $query.")
        } catch (_: Exception) { reply("לא הצלחתי להעביר את השיר ל-$label.") }
    }

    private fun openWaze(destination: String) {
        if (destination.isBlank()) { reply("לאיזו כתובת לנווט?"); return }
        val uri = Uri.parse("https://waze.com/ul?q=${Uri.encode(destination)}&navigate=yes")
        try { startActivity(Intent(Intent.ACTION_VIEW, uri)); reply("פותחת ניווט ל $destination ב-Waze.") }
        catch (_: Exception) { reply("לא הצלחתי לפתוח את Waze.") }
    }

    private fun controlSmartApp(pkg: String, name: String, spoken: String) {
        val turnOn = spoken.contains("תדליק") || spoken.contains("תפעיל") || spoken.contains("הדלק")
        val action = if (turnOn) "on" else "off"
        prefs.edit().putString("giti_target_package", pkg).putString("giti_power_action", action).apply()
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) {
            reply("$name לא נמצאה מותקנת.")
            return
        }
        val verb = if (turnOn) "להדליק" else "לכבות"
        reply("פותחת את $name ומנסה $verb דרך המסך.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
    }

    private fun openApp(pkg: String, name: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) reply("$name לא נמצאה מותקנת.")
        else { startActivity(launch); reply("פותחת את $name.") }
    }


    private fun handleContactCall(commandText: String) {
        var name = commandText.replace(Regex("(?i)גיטי|בבקשה|תתקשרי|תתקשר|תחייגי|תחייג|חייגי|חייג"), " ").trim()
        name = name.replace(Regex("^[ללא]\\s*"), "").trim()
        if (name.isBlank()) {
            reply("למי להתקשר? תגיד לי שם של איש קשר.")
            return
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingCallNumber = "CONTACT:$name"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), contactsRequest)
            return
        }
        searchContactAndConfirm(name)
    }

    private fun searchContactAndConfirm(query: String) {
        val matches = mutableListOf<Pair<String, String>>()
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
            val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val contactName = cursor.getString(nameCol) ?: continue
                val number = cursor.getString(numberCol) ?: continue
                if (contactName.contains(query, ignoreCase = true) || query.contains(contactName, ignoreCase = true)) {
                    if (matches.none { it.second == number }) matches.add(contactName to number)
                }
            }
        }
        when (matches.size) {
            0 -> reply("לא מצאתי איש קשר בשם $query.")
            1 -> confirmCall(matches[0].first, matches[0].second)
            else -> AlertDialog.Builder(this).setTitle("את מי לחייג?")
                .setItems(matches.take(8).map { "${it.first} · ${it.second}" }.toTypedArray()) { _, which ->
                    val selected = matches[which]
                    confirmCall(selected.first, selected.second)
                }.setNegativeButton("ביטול", null).show()
        }
    }

    private fun confirmCall(name: String, number: String) {
        AlertDialog.Builder(this).setTitle("לאשר שיחה?")
            .setMessage("לחייג אל $name?\\n$number")
            .setPositiveButton("כן, לחייג") { _, _ -> placeCall(number) }
            .setNegativeButton("ביטול", null).show()
    }

    private fun placeCall(number: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingCallNumber = number
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), callRequest)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}")))
            reply("מחייגת עכשיו.")
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
            reply("פתחתי את החייגן.")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == micRequest) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startWakeListening()
            } else {
                reply("בלי הרשאת מיקרופון גיטי לא יכולה לזהות את מילת ההפעלה.")
            }
        } else if (requestCode == contactsRequest) {
            val pending = pendingCallNumber
            pendingCallNumber = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && pending?.startsWith("CONTACT:") == true) {
                searchContactAndConfirm(pending.removePrefix("CONTACT:"))
            } else reply("בלי הרשאת אנשי קשר אני לא יכולה למצוא למי התכוונת.")
        } else if (requestCode == callRequest) {
            val number = pendingCallNumber
            pendingCallNumber = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && number != null) placeCall(number)
            else if (number != null) {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
                reply("פתחתי את החייגן. אפשר לחייג משם.")
            }
        }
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
        if (::localAi.isInitialized) localAi.close()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}