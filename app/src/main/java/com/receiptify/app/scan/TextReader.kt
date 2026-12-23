package com.receiptify.app.scan

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import com.receiptify.app.data.Script
import java.io.File

/**
 * Finds the text in a picture, in the letters of the country. [read] is quick and runs on every frame. Thai, Arabic and
 * Cyrillic names it can't read: [names] does, slowly, so it's only asked once a tag's price is known.
 */
class TextReader(private val context: Context, script: Script) {
    private val client = TextRecognition.getClient(
        when (script) {
            Script.CHINESE -> ChineseTextRecognizerOptions.Builder().build()
            Script.JAPANESE -> JapaneseTextRecognizerOptions.Builder().build()
            Script.KOREAN -> KoreanTextRecognizerOptions.Builder().build()
            else -> TextRecognizerOptions.DEFAULT_OPTIONS
        }
    )
    private val language = when (script) { Script.THAI -> "tha"; Script.ARABIC -> "ara"; Script.CYRILLIC -> "rus"; else -> null }
    private var tess: TessBaseAPI? = null

    fun read(b: Bitmap): List<OcrLine> {
        val text = runCatching { Tasks.await(client.process(InputImage.fromBitmap(b, 0))) }.getOrNull() ?: return emptyList()
        return text.textBlocks.flatMapIndexed { index, block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                val corners = line.cornerPoints?.takeIf { it.size == 4 }?.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) }
                OcrLine(TagText.native(line.text), box.height(), box.top, box.left, index, box.right, corners)
            }
        }
    }

    /** Null where [read] reads the country's letters by itself. */
    val names: ((Bitmap) -> List<OcrLine>)? = if (language == null) null else ::slow

    @Synchronized
    private fun slow(b: Bitmap): List<OcrLine> = runCatching {
        val api = tess ?: run {
            val dir = File(context.noBackupFilesDir, "tess")
            val data = File(dir, "tessdata/$language.traineddata")
            if (!data.exists()) {
                data.parentFile!!.mkdirs()
                val part = File(data.path + ".part")
                context.assets.open("tessdata/${data.name}").use { i -> part.outputStream().use(i::copyTo) }
                part.renameTo(data)
            }
            val fresh = TessBaseAPI()
            // Its memory isn't the garbage collector's to free.
            if (!runCatching { fresh.init(dir.path, language!!) }.getOrDefault(false)) { fresh.recycle(); return emptyList() }
            // Looking for scattered text, it finds none at all in Arabic.
            fresh.pageSegMode = if (language == "ara") TessBaseAPI.PageSegMode.PSM_AUTO else TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
            fresh.also { tess = it }
        }
        val s = minOf(1f, 1000f / b.width)
        val small = if (s == 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        val image = if (small.config == Bitmap.Config.ARGB_8888) small else small.copy(Bitmap.Config.ARGB_8888, false)
        api.setImage(image)
        api.getHOCRText(0) // Does the reading; the lines are taken from the iterator.
        val out = mutableListOf<OcrLine>()
        val it = api.resultIterator
        if (it == null) { api.clear(); return emptyList() }
        val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
        it.begin()
        do {
            val text = it.getUTF8Text(level)?.trim().orEmpty()
            val r = it.getBoundingRect(level)
            val letters = text.count { c -> c.isLetter() && c.code > 0x24F }
            val digits = text.count(Char::isDigit)
            val words = letters >= 3 && it.confidence(level) > 55 && (digits > 0 || letters > text.count { c -> !c.isWhitespace() } * 0.65)
            // Amounts too, where the country has digits of its own; in ordinary ones the quick reader is the one to trust.
            if (words || language == "ara" && text.count { c -> c in '٠'..'٩' } >= 2 && it.confidence(level) > 60) {
                out += OcrLine(TagText.native(text), (r.height() / s).toInt(), (r.top / s).toInt(), (r.left / s).toInt(), out.size, (r.right / s).toInt())
            }
        } while (it.next(level))
        it.delete()
        api.clear()
        // The copies made here, never the caller's own picture.
        if (image !== b) image.recycle()
        if (small !== b && small !== image) small.recycle()
        out
    }.getOrElse { emptyList() }

    @Synchronized
    fun close() { client.close(); tess?.recycle(); tess = null }
}
