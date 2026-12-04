package tm.terjimeci

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import kotlin.concurrent.thread

private const val AUTHOR = "Talyp-terjime"

class MainActivity : Activity() {
    private val names = listOf("Türkmen", "Iňlis", "Rus")
    private val codes = listOf("tuk_Latn", "eng_Latn", "rus_Cyrl")
    private var translator: Translator? = null
    private var busy = false

    private val main = Color.parseColor("#0F766E")
    private val soft = Color.parseColor("#E6F4F1")
    private val back = Color.parseColor("#F3F5F7")
    private val ink = Color.parseColor("#111827")
    private val grey = Color.parseColor("#6B7280")

    private lateinit var from: Spinner
    private lateinit var to: Spinner
    private lateinit var input: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var go: Button
    private lateinit var bar: ProgressBar

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun card() = column().apply {
        background = round(Color.WHITE)
        elevation = dp(2).toFloat()
        setPadding(dp(14), dp(10), dp(14), dp(8))
    }

    private fun full(top: Int = 12) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun link(value: String, action: () -> Unit) = label(value, 14f, main).apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener { action() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        gravity = Gravity.END
        views.forEach { addView(it) }
    }

    private fun spinner(selected: Int) = Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
        setSelection(selected)
        background = round(soft, 12)
        minimumHeight = dp(48)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = column().apply { setBackgroundColor(back) }

        val title = column().apply {
            addView(label("Talyp-terjime", 22f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD })
            addView(label("Internetsiz terjimeçi", 13f, Color.parseColor("#CCFBF1")))
        }
        val header = LinearLayout(this).apply {
            setBackgroundColor(main)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(8), dp(14))
            addView(ImageView(context).apply {
                setImageResource(R.drawable.logo)
                background = round(Color.WHITE, 28)
                setPadding(dp(3), dp(3), dp(3), dp(3))
            }, LinearLayout.LayoutParams(dp(56), dp(56)).apply { rightMargin = dp(12) })
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            addView(link("Barada") { about() }.apply { setTextColor(Color.WHITE) })
        }
        page.addView(header)

        val body = column().apply { setPadding(dp(14), dp(2), dp(14), dp(14)) }

        from = spinner(0)
        to = spinner(1)
        val swap = label("⇄", 24f, main).apply {
            gravity = Gravity.CENTER
            setOnClickListener {
                val a = from.selectedItemPosition
                from.setSelection(to.selectedItemPosition)
                to.setSelection(a)
            }
        }
        val languages = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(from, LinearLayout.LayoutParams(0, -2, 1f))
            addView(swap, LinearLayout.LayoutParams(dp(56), dp(48)))
            addView(to, LinearLayout.LayoutParams(0, -2, 1f))
        }
        body.addView(languages, full())

        input = EditText(this).apply {
            hint = "Teksti ýazyň…"
            textSize = 18f
            setTextColor(ink)
            setHintTextColor(grey)
            background = null
            gravity = Gravity.TOP
            minLines = 5
        }
        val inputCard = card()
        inputCard.addView(input, LinearLayout.LayoutParams(-1, -2))
        inputCard.addView(row(
            link("Goý") {
                val clip = getSystemService(ClipboardManager::class.java).primaryClip
                if (clip != null && clip.itemCount > 0) input.setText(clip.getItemAt(0).coerceToText(this))
            },
            link("Arassala") { input.setText(""); output.text = "" }
        ))
        body.addView(inputCard, full())

        go = Button(this).apply {
            text = "Terjime et"
            isAllCaps = false
            textSize = 17f
            setTextColor(Color.WHITE)
            background = round(main, 14)
            setOnClickListener { run() }
        }
        body.addView(go, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(12) })

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            visibility = View.GONE
        }
        body.addView(bar, full(8))
        status = label("", 13f, grey).apply { gravity = Gravity.CENTER }
        body.addView(status, full(4))

        output = label("", 18f, ink).apply {
            hint = "Terjime şu ýerde görüner"
            setHintTextColor(grey)
            setTextIsSelectable(true)
            minLines = 5
        }
        val outputCard = card()
        outputCard.addView(output, LinearLayout.LayoutParams(-1, -2))
        outputCard.addView(row(
            link("Taryh") { showHistory() },
            link("Nusga al") {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("terjime", output.text))
                Toast.makeText(this, "Nusga alyndy", Toast.LENGTH_SHORT).show()
            }
        ))
        body.addView(outputCard, full(8))
        body.addView(label("© 2026 $AUTHOR", 12f, grey).apply { gravity = Gravity.CENTER }, full(18))

        page.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(page)
        prepare()
    }

    private fun about() {
        AlertDialog.Builder(this)
            .setTitle("Talyp-terjime 2.0")
            .setIcon(R.drawable.logo)
            .setMessage(
                "Awtor: $AUTHOR\n© 2026\n\n" +
                "Türkmen, iňlis we rus dilleri üçin internetsiz terjimeçi.\n\n" +
                "Terjime modeli: Meta NLLB-200 (CC-BY-NC 4.0, diňe täjirçilik däl maksatlar üçin)."
            )
            .setPositiveButton("Ýap", null)
            .show()
    }

    private fun say(text: String) = runOnUiThread { status.text = text }

    private fun prepare() {
        busy = true
        go.isEnabled = false
        go.alpha = 0.5f
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            try {
                if (!Models.ready(filesDir)) {
                    runOnUiThread { bar.visibility = View.VISIBLE }
                    Models.unpack(assets, filesDir) { p ->
                        runOnUiThread {
                            bar.progress = p
                            status.text = "Ilkinji taýýarlyk: $p%"
                        }
                    }
                }
                say("Model açylýar…")
                translator = Translator(filesDir)
                say("Taýýar")
            } catch (e: Throwable) {
                say("Ýalňyşlyk: ${e.message}")
            }
            runOnUiThread {
                bar.visibility = View.GONE
                finishWork()
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    private fun finishWork() {
        busy = false
        go.isEnabled = true
        go.alpha = 1f
    }

    private fun run() {
        if (busy) return
        val t = translator ?: return prepare()
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        val src = codes[from.selectedItemPosition]
        val tgt = codes[to.selectedItemPosition]
        if (src == tgt) { output.text = text; return }
        busy = true
        go.isEnabled = false
        go.alpha = 0.5f
        status.text = "Terjime edilýär…"
        thread {
            try {
                val result = t.translate(text, src, tgt)
                remember("$text\n→ $result")
                runOnUiThread { output.text = result }
                say("Taýýar")
            } catch (e: Throwable) {
                say("Ýalňyşlyk: ${e.message}")
            }
            runOnUiThread { finishWork() }
        }
    }

    private fun history(): List<String> =
        getPreferences(MODE_PRIVATE).getString("history", "")!!
            .split('\u0001').filter { it.isNotEmpty() }

    private fun remember(entry: String) {
        val list = (listOf(entry) + history()).take(50)
        getPreferences(MODE_PRIVATE).edit().putString("history", list.joinToString("\u0001")).apply()
    }

    private fun showHistory() {
        AlertDialog.Builder(this)
            .setTitle("Taryh")
            .setMessage(history().joinToString("\n\n").ifEmpty { "Heniz terjime ýok" })
            .setPositiveButton("Ýap", null)
            .setNegativeButton("Arassala") { _, _ ->
                getPreferences(MODE_PRIVATE).edit().remove("history").apply()
            }
            .show()
    }
}
