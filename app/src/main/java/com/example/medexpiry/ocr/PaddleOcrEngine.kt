package com.example.medexpiry.ocr

import android.graphics.Bitmap
import com.example.medexpiry.MedExpiryApplication

/**
 * PaddleOCR 引擎：调用真实的 [PaddleOcrPredictor]。
 *
 * 启用步骤（见仓库根 download_paddle_models 脚本）：
 * 1) 把 ch_PP-OCRv4_det_infer.nb / ch_PP-OCRv4_rec_infer.nb / ppocr_keys_v1.txt 放入 app/src/main/assets；
 * 2) 在“设置”中将 OCR 引擎切到 PaddleOCR（模型齐全后即为可用）。
 */
class PaddleOcrEngine : OcrEngine {

    override val id = "paddle"
    override val displayName = "PaddleOCR"

    override val isConfigured: Boolean
        get() = try {
            PaddleAssets.available(MedExpiryApplication.instance)
        } catch (_: Throwable) {
            false
        }

    private var predictor: PaddleOcrPredictor? = null

    override suspend fun recognize(bitmap: Bitmap): OcrResult {
        val p = predictor
            ?: PaddleOcrPredictor(MedExpiryApplication.instance).also { predictor = it }
        return p.recognize(bitmap)
    }
}
