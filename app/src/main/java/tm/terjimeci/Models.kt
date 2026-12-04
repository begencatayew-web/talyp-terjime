package tm.terjimeci

import android.content.res.AssetManager
import java.io.File

/** Model APK-nyň içinde; ilkinji açylyşda programma papkasyna göçürilýär. */
object Models {
    private val FILES = listOf(
        "sentencepiece.bpe.model",
        "tokenizer.json",
        "encoder_model_quantized.onnx",
        "decoder_model_merged_quantized.onnx"
    )

    fun file(dir: File, name: String) = File(dir, name)

    fun ready(dir: File) = FILES.all { file(dir, it).exists() }

    fun unpack(assets: AssetManager, dir: File, progress: (Int) -> Unit) {
        val total = FILES.sumOf { name -> assets.openFd("model/$name").use { it.length } }
        var done = 0L
        var shown = -1
        for (name in FILES) {
            val target = file(dir, name)
            val size = assets.openFd("model/$name").use { it.length }
            if (target.exists() && target.length() == size) {
                done += size
                continue
            }
            val part = File(dir, "$name.part")
            assets.open("model/$name").use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 18)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val percent = (done * 100 / total).toInt()
                        if (percent != shown) { shown = percent; progress(percent) }
                    }
                }
            }
            if (!part.renameTo(target)) error("Faýly saklap bolmady")
        }
    }
}
