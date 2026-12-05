package com.example.medexpiry.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medexpiry.MedExpiryApplication
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import com.example.medexpiry.ocr.OcrEngineProvider
import com.example.medexpiry.util.DateHit
import com.example.medexpiry.util.DateParser
import com.example.medexpiry.util.DateTag
import com.example.medexpiry.util.DrugNameMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 扫码识别（分两步拍照）：
 *   第一步：只拍药品名称  -> 词库自动核对 + 识别文本人工选取 -> 人工确认
 *   第二步：只拍生产日期/有效期 -> 解析日期（支持生产日期+保质期推算）-> 确认保存
 */
class ScanViewModel(private val repo: DrugRepository) : ViewModel() {

    private val _state = MutableStateFlow<ScanState>(ScanState.Capture(ScanTarget.NAME))
    val state: StateFlow<ScanState> = _state

    /** 第一步确认下来的药品名称，等第二步拿到日期后一起入库 */
    private var pendingName: String? = null

    /** 第一步：识别药品名称 */
    fun recognizeName(bitmap: Bitmap) = recognize(bitmap, ScanTarget.NAME)

    /** 第二步：识别生产日期/有效期 */
    fun recognizeExpiry(bitmap: Bitmap) = recognize(bitmap, ScanTarget.EXPIRY)

    private fun recognize(bitmap: Bitmap, target: ScanTarget) {
        // OCR 与词库匹配都较重（尤其首次要读文件并建 bigram 倒排索引），
        // 必须放到 IO 线程，否则会卡住主线程导致界面掉帧。
        viewModelScope.launch(Dispatchers.IO) {
            _state.value = ScanState.Recognizing(target)
            runCatching {
                val result = OcrEngineProvider.current().recognize(bitmap)
                val lines = result.lines.map { it.trim() }.filter { it.isNotBlank() }
                when (target) {
                    ScanTarget.NAME -> {
                        val context = MedExpiryApplication.instance
                        val dict = DrugNameMatcher.loadDictionary(context)
                        val history = runCatching { repo.distinctNames() }.getOrDefault(emptyList())
                        // 只保留「看着像药名」的行；若全被过滤（罕见），退回前几行保证仍可人工选取
                        val nameLines = DrugNameMatcher.filterPlausibleLines(lines)
                            .ifEmpty { lines.take(6) }
                        ScanState.NameResult(
                            rawText = result.rawText,
                            lines = nameLines,
                            // 词库自动核对出的候选（内置词库 + 历史录入药名）
                            candidates = DrugNameMatcher.match(nameLines, dict, history),
                            // 兜底的启发式猜测
                            heuristic = DateParser.extractDrugName(nameLines) ?: "",
                        )
                    }

                    ScanTarget.EXPIRY -> {
                        val analysis = DateParser.analyze(result.rawText)
                        val months = DateParser.extractShelfLifeMonths(result.rawText)
                        val production = analysis.production.maxByOrNull { it.date }?.date

                        // 有效期候选（来自「有效期/失效」关键词 + 保质期推算）
                        val expiryOpts = mutableListOf<ExpiryOption>()
                        analysis.expiry.forEach { h ->
                            expiryOpts.add(
                                ExpiryOption(h.date, srcOf(h), analysis.autoExpiry == h.date)
                            )
                        }
                        // 若没有有效期关键词，则把「晚于生产日期的识别日期」作为候选
                        if (expiryOpts.isEmpty()) {
                            analysis.others.map { it.date }.distinct().sorted().forEach { d ->
                                if (production == null || d > production) {
                                    expiryOpts.add(
                                        ExpiryOption(d, "图中识别到的日期", analysis.autoExpiry == d)
                                    )
                                }
                            }
                        }

                        // 只保留合理候选：晚于生产日期，且去重（避免把批号/旧生产日期当有效期）
                        val plausible = expiryOpts
                            .filter { production == null || it.date.isAfter(production) }
                            .distinctBy { it.date }

                        // 兜底：没有任何合理有效期候选时，才把生产日期等列出来
                        val fallback = mutableListOf<ExpiryOption>()
                        production?.let { fallback.add(ExpiryOption(it, "生产日期", false)) }
                        plausible.forEach { if (it.date != production) fallback.add(it) }

                        ScanState.ExpiryResult(
                            rawText = result.rawText,
                            productionDate = production,
                            shelfLifeMonths = months,
                            suggestedExpiry = analysis.autoExpiry,
                            expiryNote = analysis.autoExpiryNote,
                            expiryCandidates = plausible,
                            dateOptions = if (plausible.isEmpty()) {
                                fallback.distinctBy { it.date }
                            } else {
                                plausible
                            },
                        )
                    }
                }
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = ScanState.Error(target, it.message ?: "识别失败") }
        }
    }

    /** 选定药名，进入第二步（拍日期） */
    fun confirmName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        pendingName = trimmed
        _state.value = ScanState.Capture(ScanTarget.EXPIRY)
    }

    /** 重拍药品名称 */
    fun retakeName() {
        pendingName = null
        _state.value = ScanState.Capture(ScanTarget.NAME)
    }

    /** 重拍日期 */
    fun retakeExpiry() {
        _state.value = ScanState.Capture(ScanTarget.EXPIRY)
    }

    /** 识别出错后重试当前步骤 */
    fun retryCurrent() {
        _state.value = ScanState.Capture(
            if (pendingName == null) ScanTarget.NAME else ScanTarget.EXPIRY
        )
    }

    /** 第二步确认日期后保存（可附带剂型、开封日期与自定义天数） */
    fun saveWithExpiry(
        expiry: LocalDate,
        note: String?,
        dosageForm: String? = null,
        openedAt: LocalDate? = null,
        customBudDays: Int? = null,
    ) {
        val name = pendingName ?: return
        viewModelScope.launch {
            repo.insert(
                Drug(
                    name = name,
                    expiryDate = expiry,
                    note = note?.takeIf { it.isNotBlank() },
                    dosageForm = dosageForm,
                    openedAt = openedAt,
                    customBudDays = customBudDays,
                )
            )
            runCatching {
                com.example.medexpiry.reminder.ReminderScheduler.runNow(MedExpiryApplication.instance)
            }
            _state.value = ScanState.Saved
        }
    }

    /** 第一步已确认的药名（第二步界面回显用） */
    fun currentName(): String? = pendingName

    /** 生成有效期候选的中文来源说明 */
    private fun srcOf(h: DateHit): String = when {
        h.raw.contains("推算") -> h.raw
        h.tag == DateTag.EXPIRY -> "有效期标注：${h.raw}"
        else -> "图中识别到的日期"
    }
}

/** 一个可选的有效期 / 日期，带来源说明与是否推荐标记 */
data class ExpiryOption(
    val date: LocalDate,
    val source: String,
    val recommended: Boolean,
)

/** 当前拍照目标 */
enum class ScanTarget { NAME, EXPIRY }

sealed interface ScanState {
    /** 拍照取景中 */
    data class Capture(val target: ScanTarget) : ScanState

    /** OCR 进行中 */
    data class Recognizing(val target: ScanTarget) : ScanState

    /** 第一步结果：药名候选（自动核对 + 人工选取） */
    data class NameResult(
        val rawText: String,
        val lines: List<String>,
        val candidates: List<DrugNameMatcher.Candidate>,
        val heuristic: String,
    ) : ScanState

    /** 第二步结果：日期解析 */
    data class ExpiryResult(
        val rawText: String,
        val productionDate: LocalDate?,
        val shelfLifeMonths: Int?,
        val suggestedExpiry: LocalDate?,
        val expiryNote: String,
        val expiryCandidates: List<ExpiryOption>,
        val dateOptions: List<ExpiryOption>,
    ) : ScanState

    data class Error(val target: ScanTarget, val msg: String) : ScanState

    data object Saved : ScanState
}
