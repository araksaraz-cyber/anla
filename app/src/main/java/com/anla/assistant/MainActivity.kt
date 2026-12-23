package com.anla.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val worker = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var conversation: TextView
    private lateinit var input: EditText
    private lateinit var listenButton: Button
    private lateinit var orb: TextView
    private var torchOn = false
    private var speechLanguage = "fa-IR"
    private val prefs by lazy { getSharedPreferences("anla_private", MODE_PRIVATE) }

    private val cyan = 0xFF55E6E0.toInt()
    private val white = 0xFFEAF2FF.toInt()
    private val muted = 0xFF9AA8BC.toInt()
    private val panel = 0xFF111A27.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildInterface()
        updateStatus("آماده‌ام؛ بنویس یا دکمه میکروفون را بزن")
    }

    private fun buildInterface() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(22, 24, 22, 26)
            setBackgroundColor(0xFF080B12.toInt())
        }

        page.addView(TextView(this).apply {
            text = "A N L A"
            textSize = 31f
            letterSpacing = .25f
            setTextColor(cyan)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))

        page.addView(TextView(this).apply {
            text = "دستیار هوشمند شخصی  •  نسخه 1.0"
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, 5, 0, 15)
        })

        orb = TextView(this).apply {
            text = "◉"
            textSize = 88f
            setTextColor(cyan)
            gravity = Gravity.CENTER
            contentDescription = "هسته آنلا"
        }
        page.addView(orb, LinearLayout.LayoutParams(-1, 150))
        orb.animate().scaleX(1.05f).scaleY(1.05f).setDuration(1300).withEndAction {
            orb.animate().scaleX(1f).scaleY(1f).setDuration(1300).start()
        }.start()

        status = TextView(this).apply {
            textSize = 15f
            setTextColor(cyan)
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 14)
        }
        page.addView(status)

        val commandPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 14, 14, 14)
            setBackgroundColor(panel)
        }
        conversation = TextView(this).apply {
            text = "سلام! من آنلا هستم.\nفرمان‌ها را فقط وقتی تو درخواست بدهی اجرا می‌کنم."
            textSize = 14f
            setTextColor(white)
            setPadding(4, 4, 4, 12)
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        commandPanel.addView(conversation)

        input = EditText(this).apply {
            hint = "مثلاً: چراغ‌قوه را روشن کن"
            setHintTextColor(muted)
            setTextColor(white)
            textSize = 15f
            setSingleLine(true)
            setPadding(12, 10, 12, 10)
            setBackgroundColor(0xFF202C3B.toInt())
        }
        commandPanel.addView(input, LinearLayout.LayoutParams(-1, 52))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }
        listenButton = Button(this).apply {
            text = "🎙  فرمان صوتی"
            setOnClickListener { startListening() }
        }
        row.addView(listenButton, LinearLayout.LayoutParams(0, 54, 1f))
        row.addView(Button(this).apply {
            text = "ارسال"
            setOnClickListener {
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) {
                    input.setText("")
                    (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                        .hideSoftInputFromWindow(input.windowToken, 0)
                    handleCommand(value)
                }
            }
        }, LinearLayout.LayoutParams(0, 54, 1f))
        commandPanel.addView(row)
        page.addView(commandPanel, LinearLayout.LayoutParams(-1, -2))

        page.addView(TextView(this).apply {
            text = "فرمان‌های سریع"
            textSize = 14f
            setTextColor(cyan)
            gravity = Gravity.START
            setPadding(4, 18, 4, 8)
        })
        val quick1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quick1.addView(quickButton("چراغ‌قوه روشن", "چراغ قوه را روشن کن"), weightParams())
        quick1.addView(quickButton("وای‌فای", "تنظیمات وای فای را باز کن"), weightParams())
        quick1.addView(quickButton("تنظیمات", "تنظیمات گوشی را باز کن"), weightParams())
        page.addView(quick1)
        val quick2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quick2.addView(quickButton("تماس", "صفحه شماره‌گیری را باز کن"), weightParams())
        quick2.addView(quickButton("آلارم", "آلارم تنظیم کن"), weightParams())
        quick2.addView(quickButton("مرورگر", "مرورگر را باز کن"), weightParams())
        page.addView(quick2)

        page.addView(Button(this).apply {
            text = "⚙  تنظیمات آنلا"
            setOnClickListener { showSettings() }
        }, LinearLayout.LayoutParams(-1, 50).apply { topMargin = 14 })

        page.addView(TextView(this).apply {
            text = "حریم خصوصی فعال است: آنلا بدون فرمان صریح تو پیام‌ها، عکس‌ها، مخاطبان یا محتوای برنامه‌ها را نمی‌خواند. عملیات حساس نیازمند تأیید توست."
            textSize = 11f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 0)
        })

        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun weightParams() = LinearLayout.LayoutParams(0, 48, 1f).apply {
        setMargins(3, 3, 3, 3)
    }

    private fun quickButton(label: String, command: String) = Button(this).apply {
        text = label
        textSize = 11f
        setOnClickListener { handleCommand(command) }
    }

    private fun updateStatus(message: String) {
        status.text = message
    }

    private fun addConversation(who: String, message: String) {
        val old = conversation.text.toString()
        conversation.text = (old + "\n\n$who: $message").takeLast(2600)
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("تشخیص گفتار در این گوشی در دسترس نیست.")
            return
        }
        try {
            recognizer?.destroy()
            recognizer = if (android.os.Build.VERSION.SDK_INT >= 31 &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else SpeechRecognizer.createSpeechRecognizer(this)

            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { updateStatus("● در حال گوش‌دادن...") }
                override fun onBeginningOfSpeech() { updateStatus("صدایت را دریافت کردم...") }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { updateStatus("در حال تبدیل صدا به متن...") }
                override fun onError(error: Int) {
                    updateStatus("تشخیص صدا انجام نشد؛ دوباره امتحان کن.")
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (spoken.isNotBlank()) {
                        addConversation("تو", spoken)
                        handleCommand(spoken)
                    } else updateStatus("صدایی تشخیص داده نشد.")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, speechLanguage)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "فرمانت را بگو")
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            updateStatus("شروع تشخیص صدا ممکن نشد.")
        }
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .replace("‌", " ").replace("ي", "ی").replace("ك", "ک")
        .replace("آ", "ا").replace(Regex("\\s+"), " ").trim()

    private fun handleCommand(raw: String) {
        val c = normalize(raw)
        addConversation("تو", raw)
        updateStatus("در حال بررسی فرمان...")
        when {
            hasAny(c, "چراغ قوه", "چراغ‌قوه", "فلاش", "fənər", "işıq") &&
                hasAny(c, "روشن", "روشنش", "on", "yandır") -> setTorch(true)
            hasAny(c, "چراغ قوه", "چراغ‌قوه", "فلاش", "fənər", "işıq") &&
                hasAny(c, "خاموش", "خاموشش", "off", "söndür") -> setTorch(false)
            hasAny(c, "اینستاگرام", "instagram") -> launchApp("com.instagram.android", "اینستاگرام")
            hasAny(c, "واتساپ", "whatsapp") -> launchApp("com.whatsapp", "واتساپ")
            hasAny(c, "تلگرام", "telegram") -> launchApp("org.telegram.messenger", "تلگرام")
            hasAny(c, "یوتیوب", "youtube") -> launchApp("com.google.android.youtube", "یوتیوب")
            hasAny(c, "نقشه", "گوگل مپ", "maps", "xəritə") -> launchApp("com.google.android.apps.maps", "نقشه")
            hasAny(c, "دوربین", "camera", "kamera") -> openExternal(Intent("android.media.action.IMAGE_CAPTURE"), "دوربین")
            hasAny(c, "وای فای", "وای‌فای", "wifi", "wi-fi") -> openSettings(Settings.ACTION_WIFI_SETTINGS, "تنظیمات وای‌فای باز شد.")
            hasAny(c, "بلوتوث", "bluetooth") -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "تنظیمات بلوتوث باز شد.")
            hasAny(c, "تنظیمات برنامه", "مجوز", "دسترسی برنامه", "permission") -> explainPermissionSettings()
            hasAny(c, "تنظیمات", "settings") -> openSettings(Settings.ACTION_SETTINGS, "تنظیمات گوشی باز شد.")
            hasAny(c, "صدا", "ولوم", "volume") && hasAny(c, "زیاد", "بالا", "بیشتر", "زیادتر", "up") -> changeVolume(true)
            hasAny(c, "صدا", "ولوم", "volume") && hasAny(c, "کم", "پایین", "کمتر", "down") -> changeVolume(false)
            hasAny(c, "تماس بگیر", "شماره گیری", "شماره‌گیری", "تماس", "call") -> askDialNumber()
            hasAny(c, "پیامک", "اس ام اس", "sms") -> askSmsDetails()
            hasAny(c, "آلارم", "زنگ بیدارباش", "alarm") -> askAlarm()
            hasAny(c, "مرورگر", "اینترنت", "browser") -> openExternal(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), "مرورگر")
            hasAny(c, "جستجو کن", "در اینترنت بگرد", "search") -> webSearch(raw)
            hasAny(c, "زبان ترکی", "ترکی آذری", "azeri", "azərbaycan") -> {
                speechLanguage = "az-AZ"; prefs.edit().putString("speech_lang", speechLanguage).apply()
                reply("زبان تشخیص گفتار روی ترکی آذربایجانی تنظیم شد.")
            }
            hasAny(c, "زبان فارسی", "فارسی") -> {
                speechLanguage = "fa-IR"; prefs.edit().putString("speech_lang", speechLanguage).apply()
                reply("زبان تشخیص گفتار روی فارسی تنظیم شد.")
            }
            else -> askGemini(raw)
        }
    }

    private fun hasAny(text: String, vararg words: String) = words.any { text.contains(normalize(it)) }

    private fun launchApp(packageName: String, name: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch == null) reply("$name روی گوشی نصب نیست یا قابل اجرا نیست.")
        else openExternal(launch, "$name باز شد.")
    }

    private fun openExternal(intent: Intent, message: String) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            reply(message)
        } catch (_: Exception) { reply("نتوانستم آن برنامه یا صفحه را باز کنم.") }
    }

    private fun setTorch(enable: Boolean) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingTorch = enable
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
            return
        }
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id == null) { reply("چراغ‌قوه در این گوشی پیدا نشد."); return }
            manager.setTorchMode(id, enable)
            torchOn = enable
            reply(if (enable) "چراغ‌قوه روشن شد." else "چراغ‌قوه خاموش شد.")
        } catch (_: Exception) { reply("کنترل چراغ‌قوه ممکن نشد؛ ممکن است دوربین در حال استفاده باشد.") }
    }

    private var pendingTorch: Boolean? = null

    private fun changeVolume(up: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI)
        reply(if (up) "صدای رسانه بیشتر شد." else "صدای رسانه کمتر شد.")
    }

    private fun openSettings(action: String, message: String) {
        try { startActivity(Intent(action)); reply(message) }
        catch (_: Exception) { reply("این صفحه تنظیمات در دسترس نیست.") }
    }

    private fun explainPermissionSettings() {
        AlertDialog.Builder(this)
            .setTitle("مدیریت دسترسی برنامه‌ها")
            .setMessage("اندروید اجازه نمی‌دهد یک برنامه معمولی، مجوز برنامه دیگری را بی‌اجازه تغییر دهد. آنلا می‌تواند صفحه تنظیمات همان برنامه را باز کند تا خودت دسترسی دوربین، میکروفون یا موقعیت را تغییر بدهی. آنلا هیچ محتوای شخصی را نمی‌خواند.")
            .setNegativeButton("لغو", null)
            .setPositiveButton("رفتن به تنظیمات برنامه‌ها") { _, _ ->
                openSettings(Settings.ACTION_APPLICATION_SETTINGS, "فهرست برنامه‌ها باز شد.")
            }.show()
    }

    private fun askDialNumber() {
        val box = EditText(this).apply {
            hint = "مثلاً 09123456789"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
        }
        AlertDialog.Builder(this).setTitle("شماره تماس")
            .setMessage("شماره را وارد کن. آنلا فقط صفحه شماره‌گیری را باز می‌کند؛ تماس بدون اقدام تو برقرار نمی‌شود.")
            .setView(box).setNegativeButton("لغو", null)
            .setPositiveButton("باز کردن شماره‌گیر") { _, _ ->
                val number = box.text.toString().trim()
                if (number.isNotBlank()) openExternal(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")), "صفحه شماره‌گیری باز شد.")
            }.show()
    }

    private fun askSmsDetails() {
        val number = EditText(this).apply { hint = "شماره گیرنده"; inputType = android.text.InputType.TYPE_CLASS_PHONE }
        val body = EditText(this).apply { hint = "متن پیام" }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0)
            addView(number); addView(body)
        }
        AlertDialog.Builder(this).setTitle("نوشتن پیامک")
            .setMessage("پیام فقط در برنامه پیامک باز می‌شود؛ ارسال خودکار انجام نمی‌شود.")
            .setView(layout).setNegativeButton("لغو", null)
            .setPositiveButton("باز کردن پیامک") { _, _ ->
                val uri = Uri.parse("smsto:${Uri.encode(number.text.toString())}")
                val intent = Intent(Intent.ACTION_SENDTO, uri).putExtra("sms_body", body.text.toString())
                openExternal(intent, "پیش‌نویس پیامک باز شد؛ برای ارسال خودت اقدام کن.")
            }.show()
    }

    private fun askAlarm() {
        val hour = EditText(this).apply { hint = "ساعت (۰ تا ۲۳)"; inputType = 2 }
        val minute = EditText(this).apply { hint = "دقیقه (۰ تا ۵۹)"; inputType = 2 }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 0); addView(hour); addView(minute)
        }
        AlertDialog.Builder(this).setTitle("تنظیم زنگ هشدار").setView(layout)
            .setNegativeButton("لغو", null)
            .setPositiveButton("ادامه") { _, _ ->
                val h = hour.text.toString().toIntOrNull()
                val m = minute.text.toString().toIntOrNull()
                if (h == null || m == null || h !in 0..23 || m !in 0..59) reply("ساعت یا دقیقه معتبر نیست.")
                else {
                    val i = Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "ANLA")
                    openExternal(i, "صفحه ثبت آلارم باز شد؛ ثبت نهایی را تأیید کن.")
                }
            }.show()
    }

    private fun webSearch(query: String) {
        val q = query.replace(Regex("(?i)جستجو کن|در اینترنت بگرد|search"), "").trim()
        openExternal(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))), "نتایج جستجو باز شد.")
    }

    private fun showSettings() {
        val options = arrayOf("تنظیم کلید هوش مصنوعی Gemini", "زبان تشخیص گفتار: فارسی", "زبان تشخیص گفتار: ترکی آذربایجانی", "حذف کلید هوش مصنوعی")
        AlertDialog.Builder(this).setTitle("تنظیمات ANLA").setItems(options) { _, which ->
            when (which) {
                0 -> enterGeminiKey()
                1 -> { speechLanguage = "fa-IR"; prefs.edit().putString("speech_lang", speechLanguage).apply(); reply("زبان فارسی انتخاب شد.") }
                2 -> { speechLanguage = "az-AZ"; prefs.edit().putString("speech_lang", speechLanguage).apply(); reply("زبان ترکی آذربایجانی انتخاب شد.") }
                3 -> { prefs.edit().remove("gemini_key").remove("gemini_iv").apply(); reply("کلید هوش مصنوعی از حافظه آنلا پاک شد.") }
            }
        }.show()
    }

    private fun enterGeminiKey() {
        val field = EditText(this).apply {
            hint = "کلید API از Google AI Studio"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("اتصال هوش مصنوعی آنلاین")
            .setMessage("کلید API را فقط از حساب خودت تهیه کن. کلید روی همین گوشی با Android Keystore رمزگذاری می‌شود و به مخزن GitHub یا سازنده برنامه ارسال نمی‌شود.")
            .setView(field).setNegativeButton("لغو", null)
            .setPositiveButton("ذخیره امن") { _, _ ->
                val key = field.text.toString().trim()
                if (key.isNotEmpty()) {
                    try { storeSecret(key); reply("کلید ذخیره شد. پرسش‌های عمومی می‌توانند به Gemini فرستاده شوند.") }
                    catch (_: Exception) { reply("ذخیره امن کلید ناموفق بود.") }
                }
            }.show()
    }

    private fun getSecret(): String? {
        val encrypted = prefs.getString("gemini_key", null) ?: return null
        val iv = Base64.decode(prefs.getString("gemini_iv", ""), Base64.DEFAULT)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(Base64.decode(encrypted, Base64.DEFAULT)), Charsets.UTF_8)
    }

    private fun storeSecret(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("gemini_key", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("gemini_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP)).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun askGemini(prompt: String) {
        val apiKey = try { getSecret() } catch (_: Exception) { null }
        if (apiKey.isNullOrBlank()) {
            reply("این فرمان محلی شناخته نشد. برای پاسخ‌گویی هوشمند آنلاین، از تنظیمات آنلا کلید Gemini را اضافه کن. فرمان‌های گوشی بدون هوش مصنوعی هم کار می‌کنند.")
            return
        }
        updateStatus("در حال دریافت پاسخ هوش مصنوعی...")
        worker.execute {
            var answer = "فعلاً پاسخ دریافت نشد؛ اتصال اینترنت را بررسی کن."
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + Uri.encode(apiKey))
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 25000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                val system = "تو ANLA، دستیار فارسی و ترکی آذربایجانی هستی. پاسخ‌ها روشن و کوتاه باشند. تو اجازه نداری ادعا کنی عملی روی گوشی انجام داده‌ای. برای انجام کارهای گوشی فقط راهنمایی کن؛ اجرای فرمان‌ها فقط از طریق فرمان‌های محلی صریح کاربر انجام می‌شود. هرگز درخواست خواندن پیام‌ها، عکس‌ها، مخاطبان یا اطلاعات خصوصی را خودسرانه مطرح نکن."
                val body = JSONObject().put("system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                    .put("generationConfig", JSONObject().put("temperature", 0.6).put("maxOutputTokens", 700))
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = BufferedReader(InputStreamReader(stream)).use { it.readText() }
                val json = JSONObject(raw)
                if (code in 200..299) {
                    answer = json.optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                        ?.optString("text") ?: "پاسخ خالی دریافت شد."
                } else answer = "خطای سرویس هوش مصنوعی ($code). کلید API و دسترسی اینترنت را بررسی کن."
            } catch (_: Exception) {
                answer = "اتصال به هوش مصنوعی برقرار نشد. اینترنت و کلید API را بررسی کن."
            } finally { connection?.disconnect() }
            runOnUiThread { reply(answer) }
        }
    }

    private fun reply(message: String) {
        updateStatus(message)
        addConversation("آنلا", message)
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "anla_reply")
    }

    override fun onInit(code: Int) {
        if (code == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("fa", "IR"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.getDefault()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == REQ_AUDIO && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
        else if (requestCode == REQ_AUDIO) reply("برای فرمان صوتی باید اجازه میکروفون را بدهی.")
        if (requestCode == REQ_CAMERA) {
            val action = pendingTorch
            pendingTorch = null
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED && action != null) setTorch(action)
            else if (action != null) reply("برای کنترل چراغ‌قوه اجازه دوربین لازم است.")
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val REQ_AUDIO = 101
        private const val REQ_CAMERA = 102
        private const val KEY_ALIAS = "ANLA_GEMINI_AES_KEY"
    }
}
