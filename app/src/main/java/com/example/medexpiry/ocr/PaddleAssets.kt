package com.example.medexpiry.ocr

import android.content.Context

/**
 * 校验 PaddleOCR 所需的模型/字典是否已放入 assets。
 */
object PaddleAssets {

    val MODEL_FILES = listOf(
        "ch_PP-OCRv4_det_infer.nb",
        "ch_PP-OCRv4_rec_infer.nb",
        "ppocr_keys_v1.txt",
    )

    fun available(context: Context): Boolean = try {
        val list = context.assets.list("")?.toSet().orEmpty()
        MODEL_FILES.all { it in list }
    } catch (_: Throwable) {
        false
    }
}
