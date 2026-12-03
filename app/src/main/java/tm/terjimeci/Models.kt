package tm.terjimeci

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Models {
    private const val BASE = "https://huggingface.co/Xenova/nllb-200-distilled-600M/resolve/main/"
    private val FILES = listOf(
        "sentencepiece.bpe.model",
        "tokenizer.json",
        "onnx/encoder_model_quantized.onnx",
        "onnx/decoder_model_merged_quantized.onnx"
    )

    fun file(dir: File, name: String) = File(dir, name.substringAfterLast('/'))

    fun ready(dir: File) = FILES.all { file(dir, it).exists() }

    fun download(dir: File, progress: (String) -> Unit) {
        FILES.forEachIndexed { i, name ->
            val target = file(dir, name)
            if (target.exists()) return@forEachIndexed
            val part = File(dir, target.name + ".part")
            val conn = URL(BASE + name).openConnection() as HttpURLConnection
            conn.connectTimeout = 30000
            conn.readTimeout = 60000
            conn.setRequestProperty("Accept-Encoding", "identity")
            try {
                if (conn.responseCode != 200) error("Serwer jogaby: ${conn.responseCode}")
                val total = conn.contentLengthLong
                var done = 0L
                var shown = 0L
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (done - shown > 2_000_000) {
                                shown = done
                                progress("Faýl ${i + 1}/${FILES.size}: ${done / 1_000_000} MB / ${total / 1_000_000} MB")
                            }
                        }
                    }
                }
                if (total > 0 && done != total) error("Ýükleme doly däl")
                if (!part.renameTo(target)) error("Faýly saklap bolmady")
            } finally {
                conn.disconnect()
            }
        }
    }
}
