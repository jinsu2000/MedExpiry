package com.example.medexpiry.ocr

/**
 * OCR 识别结果：原始整段文本 + 按行拆分，便于上层做药品名称/日期提取。
 */
data class OcrResult(
    val rawText: String,
    val lines: List<String>,
)
