package com.example.medexpiry.util

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ExpiryStatus { EXPIRED, SOON, OK }

/** 生效期限来自哪一条：包装上印的有效期 / 开封后使用期限（含自定义） */
enum class ExpiryBasis { PACKAGING, OPENED, CUSTOM }

/**
 * 一次判定的完整结果。
 *
 * UI 需要同时显示"包装有效期"和"开封后期限"两个日期——长者需要看到依据，
 * 只给一个"还能用 12 天"无法让人信服，也无法在药师面前核对。
 */
data class ExpiryInfo(
    val packagingExpiry: LocalDate,
    val openedAt: LocalDate?,
    /** 开封后期限：自定义天数 ＞ 自定义日期（旧版）＞ 剂型规则；都没有则为 null */
    val budExpiry: LocalDate?,
    /** 是否来自用户自定义（天数或旧版日期），而不是剂型默认规则 */
    val isCustomBud: Boolean,
    /** 用户填的"开封后可用天数"（仅自定义时非空） */
    val customDays: Int?,
    /** 两个期限里更早的那个，判定以它为准 */
    val effectiveExpiry: LocalDate,
    val basis: ExpiryBasis,
    val status: ExpiryStatus,
    val daysLeft: Long,
    val leadDays: Long,
)

/**
 * 过期判定：
 *  - 开封后期限 = 自定义天数（开封日 + N）＞ 自定义日期（旧版记录）＞ 开封日 + 剂型天数；
 *  - 生效期限 = min(包装有效期, 开封后期限)；
 *  - 已过期 / 临期（剩余天数 <= 提前提醒天数）/ 有效。
 *
 * 为什么自定义优先：药房标签或医生给出的"开封后 N 天"，永远高于 App 的剂型默认值。
 * 为什么取更早者：两条期限都成立，任一条到期即不应再用。
 */
object ExpiryChecker {

    fun evaluate(
        packagingExpiry: LocalDate,
        openedAt: LocalDate? = null,
        dosageFormId: String? = null,
        customBudDate: LocalDate? = null,
        customBudDays: Int? = null,
        today: LocalDate = LocalDate.now(),
        leadDays: Long = 7,
    ): ExpiryInfo {
        // 没记录开封，就不存在"开封后期限"（自定义值也一并不生效）
        val opened = openedAt
        val daysBased: LocalDate? = if (opened != null && customBudDays != null && customBudDays > 0) {
            opened.plusDays(customBudDays.toLong())
        } else {
            null
        }
        val dateBased: LocalDate? = if (opened != null) customBudDate else null
        val custom = daysBased ?: dateBased
        val ruleBased = BudRules.expiryFromOpening(opened, dosageFormId)
        val budExpiry = custom ?: ruleBased
        val isCustom = custom != null

        val useBud = budExpiry != null && budExpiry.isBefore(packagingExpiry)
        val effective = if (useBud) budExpiry!! else packagingExpiry
        return ExpiryInfo(
            packagingExpiry = packagingExpiry,
            openedAt = opened,
            budExpiry = budExpiry,
            isCustomBud = isCustom,
            customDays = if (daysBased != null) customBudDays else null,
            effectiveExpiry = effective,
            basis = if (useBud) (if (isCustom) ExpiryBasis.CUSTOM else ExpiryBasis.OPENED)
            else ExpiryBasis.PACKAGING,
            status = statusOf(effective, today, leadDays),
            daysLeft = ChronoUnit.DAYS.between(today, effective),
            leadDays = leadDays,
        )
    }

    private fun statusOf(expiry: LocalDate, today: LocalDate, leadDays: Long): ExpiryStatus = when {
        !expiry.isAfter(today) -> ExpiryStatus.EXPIRED
        ChronoUnit.DAYS.between(today, expiry) <= leadDays -> ExpiryStatus.SOON
        else -> ExpiryStatus.OK
    }

    /** 只按包装有效期判断（保留给不需要开封信息的调用方） */
    fun status(
        expiry: LocalDate,
        today: LocalDate = LocalDate.now(),
        leadDays: Long = 7,
    ): ExpiryStatus = statusOf(expiry, today, leadDays)

    /** 剩余天数（负数表示已过期天数） */
    fun daysLeft(expiry: LocalDate, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, expiry)
}
