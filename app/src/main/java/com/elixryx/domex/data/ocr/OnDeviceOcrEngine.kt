package com.elixryx.domex.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reliable, 100% offline on-device OCR engine backed by bundled ML Kit Text Recognition.
 * Guarantees OCR always works instantaneously even without internet, quota, or Cloud AI consent.
 */
object OnDeviceOcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeBitmap(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val safeBitmap = if (bitmap.config == Bitmap.Config.HARDWARE || bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        val image = InputImage.fromBitmap(safeBitmap, 0)
        val result = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText)
                }
                .addOnFailureListener { e ->
                    cont.resumeWithException(e)
                }
        }
        if (safeBitmap !== bitmap) safeBitmap.recycle()

        val blocks = result.textBlocks
            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
        val formatted = buildString {
            blocks.forEach { block ->
                val blockText = block.lines.joinToString("\n") { it.text.trim() }.trim()
                if (blockText.isNotEmpty()) {
                    appendLine(blockText)
                    appendLine()
                }
            }
        }.trim()

        formatted
    }
}
