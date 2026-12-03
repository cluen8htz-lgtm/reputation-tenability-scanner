package com.reputationtenability.scanner.doc

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** On-device text recognition (Google ML Kit). Nothing is sent to a server. */
class OcrService {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun read(bitmap: Bitmap): OcrPage {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val words = result.textBlocks.flatMap { block ->
            block.lines.flatMap { line ->
                line.elements.mapNotNull { e -> e.boundingBox?.let { Word(e.text, it.left, it.top, it.right, it.bottom) } }
            }
        }
        return OcrPage(result.text, TableLayout.rows(words))
    }

    fun close() = recognizer.close()
}
