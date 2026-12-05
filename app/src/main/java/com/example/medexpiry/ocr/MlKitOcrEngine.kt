package com.example.medexpiry.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google ML Kit 文字识别（v2 独立版，中文模块，端侧离线、默认可用）。
 *
 * 使用 ChineseTextRecognizerOptions 以支持中文药名识别；若只想识别拉丁文，
 * 可改用 `com.google.mlkit:text-recognition` + `TextRecognizerOptions.DEFAULT_OPTIONS`。
 */
class MlKitOcrEngine : OcrEngine {

    override val id = "mlkit"
    override val displayName = "Google ML Kit"

    private val recognizer =
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    override suspend fun recognize(bitmap: Bitmap): OcrResult =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = visionText.textBlocks.flatMap { block ->
                        block.lines.map { it.text }
                    }
                    cont.resume(OcrResult(visionText.text, lines))
                }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }
}
