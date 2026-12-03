package tm.terjimeci

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val names = listOf("Türkmen", "Iňlis", "Rus")
    private val codes = listOf("tuk_Latn", "eng_Latn", "rus_Cyrl")
    private var translator: Translator? = null
    private var busy = false

    private lateinit var from: Spinner
    private lateinit var to: Spinner
    private lateinit var input: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var go: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun spinner(selected: Int) = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
            setSelection(selected)
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }
        from = spinner(0)
        to = spinner(1)
        input = EditText(this).apply { hint = "Teksti ýazyň"; minLines = 4 }
        output = TextView(this).apply { textSize = 18f; setTextIsSelectable(true); minLines = 4 }
        status = TextView(this)
        go = button("Terjime et") { run() }

        box.addView(from)
        box.addView(button("⇅ Dilleri çalyş") {
            val a = from.selectedItemPosition
            from.setSelection(to.selectedItemPosition)
            to.setSelection(a)
        })
        box.addView(to)
        listOf<View>(input, go, status, output).forEach { box.addView(it) }
        box.addView(button("Nusga al") {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("terjime", output.text))
            Toast.makeText(this, "Nusga alyndy", Toast.LENGTH_SHORT).show()
        })
        box.addView(button("Taryh") { showHistory() })
        setContentView(ScrollView(this).apply { addView(box) })
        prepare()
    }

    private fun say(text: String) = runOnUiThread { status.text = text }

    private fun prepare() {
        busy = true
        go.isEnabled = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            try {
                if (!Models.ready(filesDir)) {
                    say("Model ýüklenýär (diňe bir gezek, internet gerek)…")
                    Models.download(filesDir) { say(it) }
                }
                say("Model açylýar…")
                translator = Translator(filesDir)
                say("Taýýar")
                runOnUiThread { go.text = "Terjime et" }
            } catch (e: Throwable) {
                say("Ýalňyşlyk: ${e.message}")
                runOnUiThread { go.text = "Täzeden synanyş" }
            }
            runOnUiThread {
                busy = false
                go.isEnabled = true
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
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
            runOnUiThread { busy = false; go.isEnabled = true }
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
