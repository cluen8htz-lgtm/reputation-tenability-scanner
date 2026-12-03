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
import android.media.ExifInterface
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

    /** Decode with downscaling so the long edge is at most ~[maxEdge] px, turned upright per the photo's EXIF. */
    fun load(resolver: ContentResolver, uri: Uri, maxEdge: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("Could not read a scanned page. Please scan it again.")
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val m = exifMatrix(orientation) ?: return bmp
        val upright = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (upright !== bmp) bmp.recycle()
        return upright
    }

    private fun exifMatrix(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(270f); m.postScale(-1f, 1f) }
            else -> return null
        }
        return m
    }

    /** Flatten the page inside [quad] (normalised corners TL, TR, BR, BL) into a straight rectangle. */
    fun warp(src: Bitmap, quad: List<Float>?): Bitmap {
        if (DocDetect.isFull(quad)) return src
        val q = quad!!
        val px = FloatArray(8) { i -> q[i].coerceIn(0f, 1f) * if (i % 2 == 0) src.width else src.height }
        var (w, h) = DocDetect.flattenedSize(px)
        val limit = maxOf(src.width, src.height)
        if (maxOf(w, h) > limit) { val k = limit.toFloat() / maxOf(w, h); w = maxOf(1, (w * k).toInt()); h = maxOf(1, (h * k).toInt()) }
        if (w < 16 || h < 16) return src
        val m = Matrix()
        if (!m.setPolyToPoly(px, 0, floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat()), 0, 4)) return src
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.WHITE)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** Grayscale copy of a bitmap shrunk to ~[maxEdge] px, for edge detection. */
    fun grayFrame(src: Bitmap, maxEdge: Int = 240): Triple<IntArray, Int, Int> {
        val k = minOf(1f, maxEdge.toFloat() / maxOf(src.width, src.height))
        val w = maxOf(2, (src.width * k).toInt()); val h = maxOf(2, (src.height * k).toInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()
        return Triple(IntArray(px.size) { Binarize.luma(px[it]) }, w, h)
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

    fun process(resolver: ContentResolver, uri: Uri, rotation: Int, filter: PageFilter, maxEdge: Int, quad: List<Float>? = null): Bitmap {
        val loaded = load(resolver, uri, maxEdge)
        val flat = warp(loaded, quad)
        if (flat !== loaded) loaded.recycle()
        val rotated = rotate(flat, rotation)
        if (rotated !== flat) flat.recycle()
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
