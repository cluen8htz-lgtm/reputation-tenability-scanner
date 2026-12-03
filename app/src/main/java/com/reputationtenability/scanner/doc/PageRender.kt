package com.reputationtenability.scanner.doc

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Enhancement filters for a scanned page. */
enum class PageFilter(val label: String) {
    ORIGINAL("Original"),
    GRAYSCALE("Grayscale"),
    BLACK_WHITE("B&W"),
    MAGIC("Magic color")
}

/** Decoding, rotating and filtering scanned pages. Call from a background thread. */
object PageRender {

    /** Decode with downscaling so the long edge is at most ~[maxEdge] px. */
    fun load(resolver: ContentResolver, uri: Uri, maxEdge: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("Could not read a scanned page. Please scan it again.")
    }

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return src
        val m = Matrix().apply { postRotate(d.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun filter(src: Bitmap, filter: PageFilter): Bitmap = when (filter) {
        PageFilter.ORIGINAL -> src
        PageFilter.GRAYSCALE -> withMatrix(src, ColorMatrix().apply { setSaturation(0f) })
        PageFilter.MAGIC -> {
            // Brighter paper, stronger text, a little more colour: makes photos of paper look scanned.
            val contrast = 1.35f
            val shift = (-0.5f * contrast + 0.5f) * 255f + 28f
            val cm = ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, shift,
                0f, contrast, 0f, 0f, shift,
                0f, 0f, contrast, 0f, shift,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(ColorMatrix().apply { setSaturation(1.15f) })
            withMatrix(src, cm)
        }
        PageFilter.BLACK_WHITE -> blackWhite(src)
    }

    fun process(resolver: ContentResolver, uri: Uri, rotation: Int, filter: PageFilter, maxEdge: Int): Bitmap {
        val loaded = load(resolver, uri, maxEdge)
        val rotated = rotate(loaded, rotation)
        if (rotated !== loaded) loaded.recycle()
        val out = filter(rotated, filter)
        if (out !== rotated) rotated.recycle()
        return out
    }

    private fun withMatrix(src: Bitmap, cm: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    private fun blackWhite(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(px.size) { Binarize.luma(px[it]) }
        val ink = Binarize.adaptive(gray, w, h)
        for (i in px.indices) px[i] = if (ink[i]) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun saveJpeg(bmp: Bitmap, file: File, quality: Int = 90) {
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    /** Render a PDF from the phone into page images (for "Convert file"). Returns the files written. */
    fun pdfToImages(resolver: ContentResolver, uri: Uri, dir: File, maxPages: Int): List<File> {
        val pfd = resolver.openFileDescriptor(uri, "r") ?: throw IllegalStateException("Couldn't open that PDF.")
        val out = mutableListOf<File>()
        pfd.use { fd ->
            val renderer = try {
                PdfRenderer(fd)
            } catch (e: SecurityException) {
                throw IllegalStateException("That PDF is password-protected. Unlock it first, then try again.")
            }
            try {
                for (i in 0 until minOf(renderer.pageCount, maxPages)) {
                    val page = renderer.openPage(i)
                    try {
                        val scale = 2000f / maxOf(page.width, page.height)
                        val bmp = Bitmap.createBitmap(
                            maxOf(1, (page.width * scale).toInt()), maxOf(1, (page.height * scale).toInt()), Bitmap.Config.ARGB_8888
                        )
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val f = File(dir, "import_${System.nanoTime()}_$i.jpg")
                        saveJpeg(bmp, f)
                        bmp.recycle()
                        out += f
                    } finally {
                        page.close()
                    }
                }
            } finally {
                renderer.close()
            }
        }
        return out
    }
}
