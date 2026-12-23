package com.receiptify.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.receiptify.app.scan.Box
import com.receiptify.app.scan.FrameReader
import java.io.File
import kotlin.concurrent.thread

/** Reads every photo in the app's "in" folder at a few sizes and writes what the scanner makes of each to out.txt. */
class ReplayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        // "ext": the folder adb can reach in a build that is not debuggable.
        val dir = if (intent.getBooleanExtra("ext", false)) context.getExternalFilesDir(null)!! else context.filesDir
        val part = intent.getIntExtra("part", 0)
        val verbose = intent.getBooleanExtra("v", false)
        File(dir, "in").mkdirs()
        thread {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(if (File(dir, "in/countries.txt").exists()) 1 else 2)
            val answers = File(dir, "in/countries.txt").takeIf { it.exists() }?.readLines().orEmpty().associate { it.substringBefore("	") to it.substringAfter("	") }
            val readers = java.util.concurrent.ConcurrentHashMap<com.receiptify.app.data.Script, com.receiptify.app.scan.TextReader>()
            val all = File(dir, "in").listFiles().orEmpty().filter { it.extension != "txt" }.sorted().filterIndexed { i, _ -> i % 2 == part }.map { f -> pool.submit<String> {
                com.receiptify.app.data.Region.country = com.receiptify.app.data.Countries.of(answers[f.name])
                val ocr = readers.getOrPut(com.receiptify.app.data.Region.country.script) { com.receiptify.app.scan.TextReader(context.applicationContext, com.receiptify.app.data.Region.country.script) }
                val out = StringBuilder()
                val full = BitmapFactory.decodeFile(f.path) ?: return@submit ""
                for (scale in if (answers.isEmpty()) listOf(1f, 0.55f) else listOf(1f)) {
                    val b = if (scale == 1f) full else Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
                    runCatching {
                        var text: List<com.receiptify.app.scan.OcrLine> = emptyList()
                        val seen = StringBuilder()
                        val reader = FrameReader({ x -> ocr.read(x).also { if (x.width == b.width) text = it else seen.append(" <" + it.joinToString("|") { l -> l.text } + ">") } }, ocr.names?.let { n -> { x -> n(x).also { it.forEach { l -> seen.append(" {" + l.text + "}") } } } })
                        val inner = Box(1f, 1f, b.width - 1f, b.height - 1f)
                        var t0 = System.nanoTime()
                        var result = reader.read(b, inner, null)
                        // A leaning tag is read again upright, as the next camera frame would be.
                        run { seen.clear(); t0 = System.nanoTime(); result = reader.read(b, inner, null) }
                        val ms = (System.nanoTime() - t0) / 1_000_000
                        val r = result.reading
                        if (scale == 1f) {
                            File(dir, "shots").mkdirs()
                            r.shape?.let { FrameReader.flatten(result.upright, it) }?.let { s -> File(dir, "shots/${f.name}.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
                        }
                        out.append("${f.name}\t$scale\t${r.price?.cents}\t${r.alt}\t${r.name}\t${r.promo}\t${r.perKilo}\t${r.shape?.bounds?.let { "%.0f,%.0f,%.0f,%.0f".format(it.l, it.t, it.r, it.b) }}\t${b.width}x${b.height} ${r.choice} dep ${r.deposit} ${result.hint} tilt ${reader.tilt.toInt()} ${ms}ms$seen\n")
                        if (verbose) text.forEach { l -> out.append("    ${l.text}   [${l.left},${l.top},${l.right},${l.top + l.height}]\n") }
                    }.onFailure { out.append("${f.name}\t$scale\tERROR $it\n") }
                }
                out.toString()
            } }
            val text = all.joinToString("") { it.get() }
            // The camera library and the barcode reader start too: a shrunk build can lose parts of them.
            val others = runCatching {
                val cameras = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context.applicationContext).get().availableCameraInfos.size
                val blank = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
                val codes = com.google.android.gms.tasks.Tasks.await(com.google.mlkit.vision.barcode.BarcodeScanning.getClient().process(com.google.mlkit.vision.common.InputImage.fromBitmap(blank, 0))).size
                "cameras $cameras codes $codes"
            }.getOrElse { "FAILED $it" }
            File(dir, "out$part.txt").writeText(text + "OTHERS $others\nEND\n")
            done.finish()
        }
    }
}
