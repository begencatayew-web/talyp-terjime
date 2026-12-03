package tm.terjimeci

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer

class Translator(dir: File) {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
    private val tokenizer = Tokenizer(
        Models.file(dir, "sentencepiece.bpe.model"), Models.file(dir, "tokenizer.json"))
    private val encoder = env.createSession(
        Models.file(dir, "encoder_model_quantized.onnx").path, options)
    private val decoder = env.createSession(
        Models.file(dir, "decoder_model_merged_quantized.onnx").path, options)

    private fun longs(a: LongArray) =
        OnnxTensor.createTensor(env, LongBuffer.wrap(a), longArrayOf(1, a.size.toLong()))

    fun translate(text: String, src: String, tgt: String): String =
        text.split('\n').joinToString("\n") { line ->
            line.split(Regex("(?<=[.!?…])\\s+"))
                .filter { it.isNotBlank() }
                .joinToString(" ") { sentence(it, src, tgt) }
        }

    private fun sentence(text: String, src: String, tgt: String): String {
        val words = tokenizer.encode(text).take(400).toLongArray()
        val input = longArrayOf(tokenizer.lang(src)) + words + longArrayOf(2L)
        val mask = longs(LongArray(input.size) { 1L })
        val ids = longs(input)
        val encoded = encoder.run(mapOf("input_ids" to ids, "attention_mask" to mask))
        val hidden = encoded.get(0) as OnnxTensor

        // Birinji ädim üçin boş "past"
        val empty = OnnxTensor.createTensor(
            env,
            ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder()).asFloatBuffer(),
            longArrayOf(1, 16, 0, 64))
        val pastNames = decoder.inputNames.filter { it.startsWith("past_key_values") }
        val past = HashMap<String, OnnxTensor>()
        pastNames.forEach { past[it] = empty }

        val results = ArrayList<OrtSession.Result>()
        var first: OrtSession.Result? = null
        var previous: OrtSession.Result? = null
        val out = ArrayList<Long>()
        var next = 2L
        try {
            val limit = minOf(480, words.size * 3 + 20)
            for (step in 0 until limit) {
                val tokenTensor = longs(longArrayOf(next))
                val branch = OnnxTensor.createTensor(env, booleanArrayOf(step > 0))
                val feed = HashMap<String, OnnxTensor>()
                feed["input_ids"] = tokenTensor
                feed["encoder_attention_mask"] = mask
                feed["encoder_hidden_states"] = hidden
                feed["use_cache_branch"] = branch
                feed.putAll(past)
                val result = decoder.run(feed)
                tokenTensor.close()
                branch.close()

                val logits = result.get("logits").get() as OnnxTensor
                val buf = logits.floatBuffer
                val vocab = logits.info.shape[2].toInt()
                val offset = buf.limit() - vocab
                next = if (step == 0) {
                    tokenizer.lang(tgt)
                } else {
                    var bestId = 0
                    var bestValue = -Float.MAX_VALUE
                    for (i in 0 until vocab) {
                        val v = buf.get(offset + i)
                        if (v > bestValue) { bestValue = v; bestId = i }
                    }
                    bestId.toLong()
                }

                for (name in pastNames) {
                    // encoder kesi diňe birinji ädimde hasaplanýar
                    if (step > 0 && name.contains(".encoder.")) continue
                    past[name] = result.get(name.replace("past_key_values", "present")).get() as OnnxTensor
                }
                if (step == 0) first = result else {
                    if (previous != null) { previous!!.close(); results.remove(previous!!) }
                    previous = result
                }
                results.add(result)

                if (step > 0) {
                    if (next == 2L) break
                    out.add(next)
                }
            }
        } finally {
            results.forEach { it.close() }
            empty.close()
            encoded.close()
            ids.close()
            mask.close()
        }
        return tokenizer.decode(out)
    }
}
