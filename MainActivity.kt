package com.niva.android

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var sourceLanguage = "en-US"
    private lateinit var status: TextView
    private lateinit var sourceText: TextView
    private lateinit var translatedText: TextView
    private lateinit var listenButton: Button
    private lateinit var pulse: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 17, 38)
        window.navigationBarColor = Color.rgb(10, 17, 38)
        buildScreen()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "تشخیص گفتار در این گوشی در دسترس نیست."
        }
    }

    private fun buildScreen() {
        val navy = Color.rgb(10, 17, 38)
        val panel = Color.rgb(24, 34, 62)
        val cyan = Color.rgb(73, 220, 220)
        val white = Color.WHITE

        val scroll = ScrollView(this).apply { setBackgroundColor(navy) }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 34, 24, 28)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        scroll.addView(page)
        setContentView(scroll)

        val logo = TextView(this).apply {
            text = "NiVA"
            textSize = 36f
            setTextColor(cyan)
            gravity = Gravity.CENTER
            letterSpacing = 0.12f
        }
        page.addView(logo, matchWrap())

        page.addView(label("مترجم هوشمند صوتی", white, 23f), matchWrap())
        page.addView(label("صدای زبان‌های دیگر را بشنو؛ ترجمه فارسی را ببین.", 0xFFB8C4DD.toInt(), 14f), matchWrap())

        pulse = label("●", cyan, 34f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 18)
        }
        page.addView(pulse, matchWrap())

        status = label("آماده شنیدن", cyan, 16f).apply { gravity = Gravity.CENTER }
        page.addView(status, matchWrap())

        val spinner = Spinner(this)
        val choices = listOf("English", "العربية")
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, choices)
        spinner.setSelection(0)
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                sourceLanguage = if (position == 0) "en-US" else "ar-SA"
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
        page.addView(label("زبان ورودی", white, 15f), matchWrap())
        page.addView(spinner, matchWrap())

        listenButton = Button(this).apply {
            text = "شروع شنیدن"
            textSize = 17f
            isAllCaps = false
            setOnClickListener { if (listening) stopListening() else startListening() }
        }
        val buttonParams = matchWrap()
        buttonParams.topMargin = 24
        page.addView(listenButton, buttonParams)

        page.addView(label("متن شنیده‌شده", cyan, 16f), matchWrap().apply { topMargin = 28 })
        sourceText = panelText("هنوز صدایی دریافت نشده است.")
        page.addView(sourceText, matchWrap())

        page.addView(label("ترجمه فارسی", cyan, 16f), matchWrap().apply { topMargin = 18 })
        translatedText = panelText("ترجمه در این قسمت نمایش داده می‌شود.")
        page.addView(translatedText, matchWrap())

        page.addView(label("نسخه آزمایشی ۰.۱", 0xFF8190AF.toInt(), 12f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }, matchWrap())
    }

    private fun label(textValue: String, color: Int, size: Float) = TextView(this).apply {
        text = textValue
        setTextColor(color)
        textSize = size
        gravity = Gravity.CENTER
        setPadding(0, 8, 0, 8)
    }

    private fun panelText(value: String) = TextView(this).apply {
        text = value
        textSize = 17f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(18, 22, 18, 22)
        setBackgroundColor(Color.rgb(24, 34, 62))
        minHeight = 105
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "سرویس تشخیص گفتار روی گوشی فعال نیست."
            return
        }
        listening = true
        listenButton.text = "توقف شنیدن"
        status.text = "در حال گوش دادن..."
        pulse.text = "◉"
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "گوش می‌دهم..." }
                override fun onBeginningOfSpeech() { pulse.text = "◉  ◉" }
                override fun onRmsChanged(rmsdB: Float) { pulse.text = if (rmsdB > 3) "◉  ◉  ◉" else "◉" }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "در حال پردازش صدا..." }
                override fun onError(error: Int) {
                    if (listening) {
                        status.text = "برای ادامه، دوباره صحبت کنید."
                        restartRecognition()
                    }
                }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!words.isNullOrBlank()) {
                        sourceText.text = words
                        translate(words)
                    }
                    if (listening) restartRecognition()
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!words.isNullOrBlank()) sourceText.text = words
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        restartRecognition()
    }

    private fun restartRecognition() {
        if (!listening) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, sourceLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { recognizer?.startListening(intent) } catch (_: Exception) {
            status.text = "شروع تشخیص گفتار ناموفق بود."
        }
    }

    private fun translate(words: String) {
        translatedText.text = "در حال ترجمه..."
        thread {
            try {
                val encoded = URLEncoder.encode(words, "UTF-8")
                val from = if (sourceLanguage.startsWith("ar")) "ar" else "en"
                val address = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$from%7Cfa"
                val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val translated = JSONObject(response).getJSONObject("responseData").getString("translatedText")
                runOnUiThread { translatedText.text = translated }
            } catch (_: Exception) {
                runOnUiThread { translatedText.text = "ترجمه انجام نشد؛ اتصال اینترنت را بررسی کنید." }
            }
        }
    }

    private fun stopListening() {
        listening = false
        recognizer?.stopListening()
        recognizer?.destroy()
        recognizer = null
        listenButton.text = "شروع شنیدن"
        status.text = "شنیدن متوقف شد"
        pulse.text = "●"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else if (requestCode == 41) {
            status.text = "برای استفاده، اجازه میکروفون لازم است."
        }
    }

    override fun onDestroy() {
        listening = false
        recognizer?.destroy()
        super.onDestroy()
    }
}
