package tm.terjimeci

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer

/** SentencePiece (unigram) tokenizeri; NLLB belgileri: spm id + 1. */
class Tokenizer(modelFile: File, jsonFile: File) {
    private val pieces = ArrayList<String>()
    private val ids = HashMap<String, Int>()
    private val scores = ArrayList<Float>()
    private var maxLen = 1
    private var minScore = 0f
    private val langIds = HashMap<String, Long>()

    init {
        val b = ByteBuffer.wrap(modelFile.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        while (b.hasRemaining()) {
            val tag = varint(b).toInt()
            if (tag == 0x0A) {
                val end = varint(b).toInt() + b.position()
                var piece = ""
                var score = 0f
                var type = 1
                while (b.position() < end) {
                    when (val t = varint(b).toInt()) {
                        0x0A -> {
                            val s = ByteArray(varint(b).toInt())
                            b.get(s)
                            piece = String(s, Charsets.UTF_8)
                        }
                        0x15 -> score = b.float
                        0x18 -> type = varint(b).toInt()
                        else -> skip(b, t)
                    }
                }
                if (type == 1) {
                    ids[piece] = pieces.size
                    maxLen = maxOf(maxLen, piece.length)
                    minScore = minOf(minScore, score)
                }
                pieces.add(piece)
                scores.add(score)
            } else skip(b, tag)
        }
        val json = jsonFile.readText()
        for (code in listOf("tuk_Latn", "eng_Latn", "rus_Cyrl")) {
            val m = Regex("\\{[^{}]*\"content\"\\s*:\\s*\"$code\"[^{}]*\\}").find(json)
                ?: error("Dil kody tapylmady: $code")
            langIds[code] = Regex("\"id\"\\s*:\\s*(\\d+)").find(m.value)!!.groupValues[1].toLong()
        }
    }

    private fun varint(b: ByteBuffer): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val x = b.get().toInt()
            result = result or ((x and 0x7F).toLong() shl shift)
            if (x and 0x80 == 0) return result
            shift += 7
        }
    }

    private fun skip(b: ByteBuffer, tag: Int) {
        when (tag and 7) {
            0 -> varint(b)
            1 -> b.position(b.position() + 8)
            2 -> { val n = varint(b).toInt(); b.position(b.position() + n) }
            5 -> b.position(b.position() + 4)
            else -> error("Model faýly nädogry")
        }
    }

    fun lang(code: String) = langIds.getValue(code)

    fun encode(text: String): LongArray {
        val norm = Normalizer.normalize(text, Normalizer.Form.NFKC).trim()
        val s = "▁" + norm.replace(Regex("\\s+"), "▁")
        val n = s.length
        val best = FloatArray(n + 1) { -Float.MAX_VALUE }
        val from = IntArray(n + 1)
        val id = IntArray(n + 1)
        best[0] = 0f
        for (i in 0 until n) {
            if (best[i] == -Float.MAX_VALUE) continue
            var found = false
            for (j in i + 1..minOf(n, i + maxLen)) {
                val p = ids[s.substring(i, j)] ?: continue
                if (j == i + 1) found = true
                val v = best[i] + scores[p]
                if (v > best[j]) { best[j] = v; from[j] = i; id[j] = p }
            }
            if (!found) { // näbelli nyşan
                val v = best[i] + minScore - 10f
                if (v > best[i + 1]) { best[i + 1] = v; from[i + 1] = i; id[i + 1] = 0 }
            }
        }
        val out = ArrayList<Long>()
        var pos = n
        while (pos > 0) {
            out.add(if (id[pos] == 0) 3L else id[pos] + 1L)
            pos = from[pos]
        }
        out.reverse()
        return out.toLongArray()
    }

    fun decode(tokens: List<Long>): String {
        val sb = StringBuilder()
        for (t in tokens) {
            val i = (t - 1).toInt()
            if (t > 3 && i < pieces.size) sb.append(pieces[i])
        }
        return sb.toString().replace('▁', ' ').trim()
    }
}
