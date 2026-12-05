package com.example.medexpiry.util

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 开封后使用期限（BUD, beyond-use date）。
 *
 * 为什么要有这一层：药盒上印的"有效期至"是**未开封**状态下的期限；一旦开封，
 * 眼用制剂、口服液、胰岛素等会因污染与降解而提前失效，包装上通常不写这个日子。
 * 长者家里最容易出事的恰恰是这一类"打开以后还能放多久"。
 *
 * 数据口径（务必注意，2026-11-24 按实证证据修订）：
 *  - days 的取值来自 `分析报告/07_药物可用期限-实证证据.md` 的逐条判定，
 *    分「强证据支持」「惯例」「无直接证据」三档；
 *  - 具体产品必须以说明书或药师意见为准，App 只做提示，不做判断；
 *  - 每条都带 [basis] 文案，详情页原样展示，让使用者看到依据而不是一个黑箱数字；
 *  - 「其他」剂型没有默认天数，由用户自己填"开封后可用天数"。
 */
object BudRules {

    /** 剂型定义。days 为 null 表示该剂型不适用"开封后期限"，仍按包装有效期。 */
    enum class DosageForm(
        val id: String,
        val label: String,
        val days: Int?,
        val basis: String,
    ) {
        EYE_DROP(
            id = "eye_drop",
            label = "滴眼液 / 眼膏",
            days = 28,
            basis = "《中国药典》规定：眼用制剂启用后最多使用 4 周（28 天）。" +
                "说明书标注更短（如 7 天、15 天）的，以说明书为准。" +
                "出现混浊、变色、沉淀，或瓶口曾接触眼睑、与他人共用，应提前停用。",
        ),
        EAR_DROP(
            id = "ear_drop",
            label = "滴耳液 / 滴鼻液",
            days = 28,
            basis = "同属多剂量水性制剂，按 4 周保守处理；以说明书或药房标签为准。",
        ),
        /**
         * 调配类（抗生素混悬液、药房分装的口服液）。
         * 这类最容易被当成"糖浆能放很久"，实际上室温下几天就明显降解。
         */
        SUSPENSION(
            id = "suspension",
            label = "调配混悬液 / 抗生素糖浆",
            days = 7,
            basis = "调配后的混悬液在室温下数天即明显降解（有效成分几天内显著下降），" +
                "一般建议 7 天内用完并冷藏；含抗菌成分者按疗程用完即弃。",
        ),
        /**
         * 原厂包装、含防腐剂的口服液/糖浆。
         */
        SYRUP(
            id = "syrup",
            label = "原厂糖浆 / 口服液",
            days = 28,
            basis = "含防腐剂的原厂口服液，开瓶后 28 天内用完有稳定性数据支持；" +
                "部分指引给到 6 个月，这里取较保守的值。未开封按包装有效期。",
        ),
        INSULIN(
            id = "insulin",
            label = "胰岛素",
            days = 28,
            basis = "说明书通常要求：开封（开始使用）后 28 天内用完，室温不超过 30 °C，避免高温与冷冻。" +
                "若反复超过 30 °C 或曾经冷冻，请咨询药师，通常建议缩短到 14 天。",
        ),
        OINTMENT(
            id = "ointment",
            label = "外用软膏（管装）",
            days = 90,
            basis = "管装软膏规范取用时，研究见 6 个月仍无微生物污染；药房惯例取 3 个月。" +
                "出现变色、异味、出水即停用。",
        ),
        OINTMENT_JAR(
            id = "ointment_jar",
            label = "外用软膏（盒装 / 手指取用）",
            days = 30,
            basis = "盒装或罐装需用手指取用，反复污染风险明显较高（研究报道约四分之一膏体培养阳性），取 1 个月。",
        ),
        TABLET(
            id = "tablet",
            label = "片剂 / 胶囊",
            days = null,
            basis = "片剂与胶囊通常按包装有效期判断；开封后注意防潮，出现变色、碎裂、粘连即停用。",
        ),
        OTHER(
            id = "other",
            label = "其他 / 不确定",
            days = null,
            basis = "未选择剂型，按包装有效期判断；选「其他」时可自行填「开封后可用天数」，以药房标签为准。",
        ),
        ;

        companion object {
            fun fromId(id: String?): DosageForm =
                entries.firstOrNull { it.id == id } ?: OTHER
        }
    }

    /** 界面下拉用的顺序（把最常见的长者用药放前面） */
    val selectable: List<DosageForm> = listOf(
        DosageForm.TABLET,
        DosageForm.EYE_DROP,
        DosageForm.SYRUP,
        DosageForm.SUSPENSION,
        DosageForm.INSULIN,
        DosageForm.OINTMENT,
        DosageForm.OINTMENT_JAR,
        DosageForm.EAR_DROP,
        DosageForm.OTHER,
    )

    fun daysFor(dosageFormId: String?): Int? = DosageForm.fromId(dosageFormId).days

    fun basisFor(dosageFormId: String?): String = DosageForm.fromId(dosageFormId).basis

    fun labelFor(dosageFormId: String?): String = DosageForm.fromId(dosageFormId).label

    /**
     * 开封后到期日 = 开封日 + 天数。到期日当天仍可用，次日起作废，
     * 与"标注到月 = 当月最后一天"的口径一致（不满一天按一天算）。
     */
    fun expiryFromOpening(openedAt: LocalDate?, dosageFormId: String?): LocalDate? {
        val days = daysFor(dosageFormId) ?: return null
        val opened = openedAt ?: return null
        return opened.plusDays(days.toLong())
    }

    /** 剩余天数（负数表示已过期天数） */
    fun daysLeft(expiry: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiry)
}
