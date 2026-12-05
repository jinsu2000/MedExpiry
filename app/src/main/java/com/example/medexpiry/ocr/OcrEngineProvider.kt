package com.example.medexpiry.ocr

/**
 * OCR 引擎注册与切换中心。运行时通过 [select] 切换，[current] 返回当前引擎。
 * 默认 ML Kit（默认可用）；PaddleOCR 在配置完成后即可切换。
 */
object OcrEngineProvider {

    private val engines: List<OcrEngine> = listOf(
        MlKitOcrEngine(),
        PaddleOcrEngine(),
    )

    private var selectedId: String = "mlkit"

    fun availableEngines(): List<OcrEngine> = engines

    fun select(id: String) {
        if (engines.any { it.id == id }) selectedId = id
    }

    fun current(): OcrEngine =
        engines.firstOrNull { it.id == selectedId } ?: engines.first()
}
