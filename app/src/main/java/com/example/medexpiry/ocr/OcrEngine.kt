package com.example.medexpiry.ocr

import android.graphics.Bitmap

/**
 * OCR 引擎统一抽象。新增引擎只需实现本接口并在 [OcrEngineProvider] 注册，
 * 上层（ScanViewModel）完全不感知具体实现，做到“可切换”。
 */
interface OcrEngine {
    /** 引擎唯一标识，用于设置项持久化 */
    val id: String

    /** 展示名称 */
    val displayName: String

    /** 是否已正确配置、可立即使用（PaddleOCR 未接入模型时为 false） */
    val isConfigured: Boolean
        get() = true

    /** 识别一张位图，返回文本结果 */
    suspend fun recognize(bitmap: Bitmap): OcrResult
}
