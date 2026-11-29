package com.jarvis.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import javax.xml.parsers.DocumentBuilderFactory
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), RecognitionListener {
    private val cyan = Color.parseColor("#2DE2FF")
    private val amber = Color.parseColor("#FFB347")
    private lateinit var core: View
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var mediaWrap: ScrollView
    private lateinit var imgRow: LinearLayout
    private lateinit var newsBox: LinearLayout
    private var tts: TextToSpeech? = null
    private var busy = false
    private var sr: SpeechRecognizer? = null
    private val hist = ArrayList<Pair<String, String>>()
    private val prefs by lazy { getSharedPreferences("jv", MODE_PRIVATE) }
    private val tagRe = Regex("\\[\\[(AC|SAYAC|ALARM|MUZIK|RESIM|HABER):([^\\]]*)\\]\\]")
    private val apps = mapOf(
        "whatsapp" to "com.whatsapp", "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android", "telegram" to "org.telegram.messenger",
        "spotify" to "com.spotify.music", "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm", "chrome" to "com.android.chrome",
        "x" to "com.twitter.android", "tiktok" to "com.zhiliaoapp.musically",
        "netflix" to "com.netflix.mediaclient"
    )

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.parseColor("#02070D")
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#02070D"))
            setPadding(dp(16), dp(32), dp(16), dp(12))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val title = TextView(this).apply {
            text = "J.A.R.V.I.S."; setTextColor(cyan); textSize = 18f
            typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.2f
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "⚙"; setTextColor(cyan); textSize = 22f
            setOnClickListener { askKey() }
        })
        root.addView(header)

        core = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(40, 45, 226, 255))
                setStroke(dp(4), cyan)
            }
            setOnClickListener { toggleMic() }
        }
        root.addView(core, LinearLayout.LayoutParams(dp(150), dp(150)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(18); bottomMargin = dp(10)
        })
        ObjectAnimator.ofPropertyValuesHolder(
            core,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.08f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.08f)
        ).apply {
            duration = 1000; repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE; start()
        }

        status = TextView(this).apply { gravity = Gravity.CENTER; textSize = 12f; letterSpacing = 0.15f }
        root.addView(status)
        setStatus("DOKUN VE KONUŞ", cyan)

        logView = TextView(this).apply { setTextColor(Color.parseColor("#CDF6FF")); textSize = 15f }
        scroll = ScrollView(this).apply { addView(logView) }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        imgRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        newsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val media = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A1A24"))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(HorizontalScrollView(this@MainActivity).apply { addView(imgRow) })
            addView(newsBox)
        }
        mediaWrap = ScrollView(this).apply { visibility = View.GONE; addView(media) }
        root.addView(mediaWrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(210)))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        input = EditText(this).apply {
            hint = "Komut gir…"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Button(this).apply {
            text = "➤"
            setOnClickListener { val t = input.text.toString().trim(); if (t.isNotEmpty()) ask(t) }
        })
        root.addView(row)
        setContentView(root)

        addLog("JARVIS", "Çembere dokunup konuş veya yaz.")
        tts = TextToSpeech(this) { s ->
            if (s == TextToSpeech.SUCCESS) {
                tts?.language = Locale("tr", "TR")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { runOnUiThread { setStatus("DOKUN VE KONUŞ", cyan) } }
                    override fun onError(id: String?) { runOnUiThread { setStatus("DOKUN VE KONUŞ", cyan) } }
                })
            }
        }
        if ((prefs.getString("gk", "") ?: "").isEmpty()) root.post { askKey() }
    }

    private fun setStatus(t: String, c: Int) { status.text = t; status.setTextColor(c) }

    private fun addLog(who: String, text: String) {
        logView.append("\n$who\n$text\n")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun askKey() {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("gk", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API anahtarı")
            .setMessage("aistudio.google.com adresinden ücretsiz anahtar al. Ücretsiz katmanda gönderdiğin metinler Google tarafından ürün geliştirmede kullanılabilir. Anahtar yalnızca bu telefonda saklanır.")
            .setView(et)
            .setPositiveButton("Kaydet") { _, _ -> prefs.edit().putString("gk", et.text.toString().trim()).apply() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun toggleMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1); return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { setStatus("SES TANIMA YOK", amber); return }
        tts?.stop()
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(this) }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        sr?.startListening(i)
        setStatus("DİNLİYORUM…", amber)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) toggleMic()
    }

    override fun onResults(r: Bundle?) {
        val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (t.isNullOrBlank()) setStatus("DOKUN VE KONUŞ", cyan) else ask(t)
    }
    override fun onPartialResults(r: Bundle?) {
        r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input.setText(it) }
    }
    override fun onError(e: Int) { setStatus("DUYAMADIM, TEKRAR DOKUN", amber) }
    override fun onReadyForSpeech(p: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(v: Float) {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(t: Int, p: Bundle?) {}

    private fun ask(text: String) {
        val key = prefs.getString("gk", "") ?: ""
        if (key.isEmpty()) { askKey(); return }
        if (busy) { addLog("SİSTEM", "Önceki cevap bekleniyor, biraz bekle."); return }
        addLog("SEN", text); input.setText("")
        setStatus("İŞLENİYOR…", cyan)
        hist.add("user" to text)
        busy = true
        Thread {
            try {
                val reply = gemini(key)
                runOnUiThread { busy = false; handleReply(reply) }
            } catch (e: Exception) {
                runOnUiThread {
                    busy = false
                    hist.removeAt(hist.size - 1)
                    addLog("SİSTEM", "Hata: ${e.message}")
                    setStatus("DOKUN VE KONUŞ", cyan)
                }
            }
        }.start()
    }

    private fun gemini(key: String): String {
        val now = SimpleDateFormat("d MMMM yyyy EEEE HH:mm", Locale("tr", "TR")).format(Date())
        val sys = "Sen J.A.R.V.I.S. adında, nazik, kısa ve net konuşan bir Türkçe sesli asistansın. " +
            "Yanıtlarını en fazla 3 kısa cümle tut, biçimlendirme kullanma. Şu an: $now. " +
            "Eylemler: kullanıcı bir uygulama açmak isterse yanıtının sonuna [[AC:ad]] ekle " +
            "(ad: ${apps.keys.joinToString(", ")}, kamera, ayarlar). " +
            "Belirli bir süre sonra hatırlatma isterse [[SAYAC:saniye|hatırlatma metni]], " +
            "belirli bir saatte isterse [[ALARM:SS:DD|hatırlatma metni]], " +
            "şarkı veya müzik açmak isterse [[MUZIK:şarkı ve sanatçı]] ekle. " +
            "Bir şeyin görseli işe yarayacaksa [[RESIM:konu]] (konu Vikipedi'de aranacak kısa bir ad), " +
            "güncel haber veya gündem istenirse [[HABER:konu]] ekle (genel gündem için [[HABER:]]). " +
            "Etiketleri yalnızca bu istekler için kullan ve kısa bir onay cümlesi yaz. " +
            "Başka uygulamalardaki mesajları okuyamadığını, gerekirse söyle."
        val recent = hist.takeLast(12).toMutableList()
        while (recent.isNotEmpty() && recent[0].first != "user") recent.removeAt(0)
        val contents = JSONArray()
        for ((role, t) in recent) {
            contents.put(JSONObject().put("role", role)
                .put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 500))
        var last = "bağlantı kurulamadı"
        val errs = ArrayList<String>()
        for (m in listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-flash-latest")) {
          try {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                .openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 10000; c.readTimeout = 25000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
            if (code in 200..299) {
                val parts = JSONObject(s).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                return sb.toString().trim()
            }
            last = "HTTP $code"
            errs.add("$m: HTTP $code")
            if (code != 404 && code != 429 && code != 500 && code != 503) {
                last += ": " + try { JSONObject(s).getJSONObject("error").getString("message") } catch (e: Exception) { s.take(120) }
                errs[errs.size - 1] = "$m: $last"
                break
            }
          } catch (e: java.io.IOException) {
            last = "zaman aşımı, tekrar dene"
            errs.add("$m: ${e.javaClass.simpleName}")
          }
        }
        throw Exception(if (errs.isEmpty()) last else errs.joinToString("\n"))
    }

    private fun handleReply(raw: String) {
        hist.add("model" to raw)
        val tags = tagRe.findAll(raw).toList()
        val text = tagRe.replace(raw, "").trim().ifEmpty { "Tamam." }
        addLog("JARVIS", text)
        setStatus("KONUŞUYORUM…", cyan)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "j")
        for (m in tags) core.postDelayed({ act(m.groupValues[1], m.groupValues[2]) }, 1500)
    }

    private fun act(k: String, v: String) {
        if (k == "RESIM") { showImages(v.trim()); return }
        if (k == "HABER") { showNews(v.trim()); return }
        try {
            val i: Intent? = when (k) {
                "AC" -> when (val n = v.trim().lowercase()) {
                    "kamera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    "ayarlar" -> Intent(Settings.ACTION_SETTINGS)
                    else -> apps[n]?.let { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(it) }
                }
                "SAYAC" -> {
                    val p = v.split("|")
                    Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, p[0].trim().toInt())
                        .putExtra(AlarmClock.EXTRA_MESSAGE, p.getOrElse(1) { "Hatırlatma" }.trim())
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                }
                "ALARM" -> {
                    val p = v.split("|")
                    val hm = p[0].trim().split(":")
                    Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, hm[0].toInt())
                        .putExtra(AlarmClock.EXTRA_MINUTES, hm[1].toInt())
                        .putExtra(AlarmClock.EXTRA_MESSAGE, p.getOrElse(1) { "Hatırlatma" }.trim())
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                }
                "MUZIK" -> Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                    .putExtra(SearchManager.QUERY, v.trim())
                    .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                else -> null
            }
            if (i == null) { addLog("SİSTEM", "Bu uygulamayı tanımıyorum: $v"); return }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(i)
            } catch (e: Exception) {
                if (k != "MUZIK") throw e
                val q = URLEncoder.encode(v.trim(), "UTF-8")
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (e: Exception) {
            addLog("SİSTEM", "Eylem yapılamadı: ${e.message}")
        }
    }

    private val ua = "JarvisApp/1.0 (personal voice assistant)"

    private fun fetch(u: String): ByteArray {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", ua)
        return c.inputStream.use { it.readBytes() }
    }

    private fun showImages(q: String) {
        setStatus("GÖRSELLER ARANIYOR…", cyan)
        Thread {
            try {
                val urls = ArrayList<String>()
                for (lang in listOf("tr", "en")) {
                    val api = "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrlimit=6" +
                        "&prop=pageimages&piprop=thumbnail&pithumbsize=480&format=json&gsrsearch=" + URLEncoder.encode(q, "UTF-8")
                    val pages = JSONObject(String(fetch(api))).optJSONObject("query")?.optJSONObject("pages")
                    if (pages != null) {
                        for (k in pages.keys()) {
                            val src = pages.getJSONObject(k).optJSONObject("thumbnail")?.optString("source") ?: ""
                            if (src.isNotEmpty()) urls.add(src)
                        }
                    }
                    if (urls.isNotEmpty()) break
                }
                val bmps = urls.take(4).mapNotNull {
                    try { val b = fetch(it); BitmapFactory.decodeByteArray(b, 0, b.size) } catch (e: Exception) { null }
                }
                runOnUiThread {
                    imgRow.removeAllViews()
                    for (bmp in bmps) {
                        imgRow.addView(ImageView(this).apply {
                            setImageBitmap(bmp); scaleType = ImageView.ScaleType.CENTER_CROP
                        }, LinearLayout.LayoutParams(dp(150), dp(150)).apply { rightMargin = dp(8) })
                    }
                    if (bmps.isEmpty()) addLog("SİSTEM", "Görsel bulunamadı: $q") else mediaWrap.visibility = View.VISIBLE
                    setStatus("DOKUN VE KONUŞ", cyan)
                }
            } catch (e: Exception) {
                runOnUiThread { addLog("SİSTEM", "Görsel alınamadı: ${e.message}"); setStatus("DOKUN VE KONUŞ", cyan) }
            }
        }.start()
    }

    private fun showNews(q: String) {
        setStatus("HABERLER ALINIYOR…", cyan)
        Thread {
            try {
                val u = if (q.isBlank()) "https://news.google.com/rss?hl=tr&gl=TR&ceid=TR:tr"
                else "https://news.google.com/rss/search?hl=tr&gl=TR&ceid=TR:tr&q=" + URLEncoder.encode(q, "UTF-8")
                val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(fetch(u)))
                val items = doc.getElementsByTagName("item")
                val list = ArrayList<Pair<String, String>>()
                for (i in 0 until minOf(items.length, 6)) {
                    val el = items.item(i) as org.w3c.dom.Element
                    val t = el.getElementsByTagName("title").item(0)?.textContent ?: continue
                    val l = el.getElementsByTagName("link").item(0)?.textContent ?: ""
                    list.add(t to l)
                }
                runOnUiThread {
                    newsBox.removeAllViews()
                    for ((t, l) in list) {
                        newsBox.addView(TextView(this).apply {
                            text = "• $t"; setTextColor(Color.parseColor("#CDF6FF")); textSize = 14f
                            setPadding(0, dp(6), 0, dp(6))
                            setOnClickListener {
                                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l))) } catch (e: Exception) {}
                            }
                        })
                    }
                    if (list.isEmpty()) addLog("SİSTEM", "Haber bulunamadı.") else {
                        mediaWrap.visibility = View.VISIBLE
                        val say = list.take(3).joinToString(". ") { it.first.substringBeforeLast(" - ") }
                        tts?.speak("Öne çıkanlar. $say", TextToSpeech.QUEUE_ADD, null, "n")
                    }
                    setStatus("DOKUN VE KONUŞ", cyan)
                }
            } catch (e: Exception) {
                runOnUiThread { addLog("SİSTEM", "Haberler alınamadı: ${e.message}"); setStatus("DOKUN VE KONUŞ", cyan) }
            }
        }.start()
    }

    override fun onDestroy() {
        sr?.destroy(); tts?.shutdown()
        super.onDestroy()
    }
}
