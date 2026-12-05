package com.example.medexpiry.util

import java.time.LocalDate
import java.time.YearMonth
import java.util.regex.Pattern

/**
 * 从 OCR 文本中提取药品名称与有效期。
 *
 * 依据《药品说明书和标签管理规定》(局令第24号) 第二十三条:
 *  - 有效期按「年、月、日」顺序标注,年份 4 位开头 → 不用纠结月日顺序。
 *  - 标准写法: 有效期至 ××××年××月 / ××××年××月××日 / ××××.××. / ××××/××/××。
 *  - 实务口径: 标注到月 = 当月最后一天可用。
 *
 * 解析策略(见 [analyze]):
 *  1. 优先用「有效期/失效日期/EXP/USE BY/保质期至」关键词定位有效期。
 *  2. 用「生产日期/生产/MFG」定位生产日期,配合保质期月数推算有效期。
 *  3. 若无有效期关键词,则用「有效期必晚于生产日期」的相对关系消歧:
 *     已知生产日期时取晚于它的识别日期; 否则取图中识别到的最晚日期。
 *  4. 约束校验: 自动选出的有效期若早于已知生产日期(多为 OCR 错位),降级改用更晚的识别日期。
 */
enum class DatePrecision { DAY, MONTH, YEAR }

enum class DateTag { EXPIRY, PRODUCTION, BARE }

data class DateHit(
    val date: LocalDate,
    val precision: DatePrecision,
    val tag: DateTag,
    val raw: String,
)

data class DateAnalysis(
    /** 生产日期候选(来自「生产日期/生产」关键词) */
    val production: List<DateHit>,
    /** 有效期候选(来自「有效期/失效」关键词 + 保质期推算),已含来源说明 */
    val expiry: List<DateHit>,
    /** 无关键词时图中识别到的其它日期(批号/孤立日期已尽量排除) */
    val others: List<DateHit>,
    /** 自动推荐的有效期 */
    val autoExpiry: LocalDate?,
    /** 自动推荐依据的中文说明 */
    val autoExpiryNote: String,
)

object DateParser {

    // 完整 年-月-日
    private val fullDate = Pattern.compile(
        """(\d{4})\s*[.\-/年]\s*(\d{1,2})\s*[.\-/月]\s*(\d{1,2})"""
    )
    // 到月: 2025年08月 / 2025.08 / 2025/08
    private val monthDate = Pattern.compile(
        """(\d{4})\s*[.\-/年]\s*(\d{1,2})\s*月?"""
    )
    // 到年: 2025年
    private val yearDate = Pattern.compile("""(\d{4})\s*年""")
    // 8 位连续数字: 前 4 位年 + 后 4 位 MMDD(中国规范年开头)
    private val flatDate = Pattern.compile("""(\d{4})(\d{2})(\d{2})""")

    private val expiryKw = Pattern.compile(
        """(有效期至|有效期|失效日期|失效期|保质期至|保质期|EXP|USE\s*BY)""",
        Pattern.CASE_INSENSITIVE
    )
    private val prodKw = Pattern.compile(
        """(生产日期|生产|制造日期|MFG|MANUFACTURE)""", Pattern.CASE_INSENSITIVE
    )
    private val shelfLife = Pattern.compile("""保质期\s*(\d{1,3})\s*(个月|月|年|天|日)?""")

    // 这些关键词所在行的数字大概率是批号/文号,不应当作日期
    private val noiseKw = setOf(
        "批号", "批准文号", "国药准字", "条形码", "注册证号", "标准编号", "执行标准", "产品批号"
    )

    // 常见 OCR 数字混淆: 互为候选(0↔8, 1↔7, 3↔9, 5↔6)
    private val confusable = mapOf(
        '0' to "8", '8' to "0",
        '1' to "7", '7' to "1",
        '3' to "9", '9' to "3",
        '5' to "6", '6' to "5",
    )

    fun analyze(text: String): DateAnalysis {
        val lines = text.split('\n', '。', '；', ';')
        val production = mutableListOf<DateHit>()
        val expiry = mutableListOf<DateHit>()
        val others = mutableListOf<DateHit>()

        for (line in lines) {
            val isNoise = noiseKw.any { line.contains(it) }
            for ((date, prec, raw) in extractLineDates(line)) {
                // 取日期命中附近的上下文判断它属于「生产」还是「有效期」,
                // 避免一行同时含「生产日期」与「保质期」时整行被误归一类。
                val idx = line.indexOf(raw).takeIf { it >= 0 } ?: 0
                val ctx = line.substring(
                    maxOf(0, idx - 8),
                    minOf(line.length, idx + raw.length + 8),
                )
                val isProd = prodKw.matcher(ctx).find()
                val isExp = !isProd && expiryKw.matcher(ctx).find()
                val hit = DateHit(date, prec, DateTag.BARE, raw)
                when {
                    isProd -> production.add(hit.copy(tag = DateTag.PRODUCTION))
                    isExp -> expiry.add(hit.copy(tag = DateTag.EXPIRY))
                    !isNoise -> others.add(hit)
                    else -> { /* 噪声行(批号/文号)的日期直接丢弃 */ }
                }
            }
        }

        // 保质期推算: 生产日期 + N 个月 -> 当月最后一天(与「标注到月=当月最后一天」口径一致)
        val months = extractShelfLifeMonths(text)
        if (months != null) {
            for (p in production) {
                val last = p.date.plusMonths(months.toLong()).let { YearMonth.from(it).atEndOfMonth() }
                expiry.add(
                    DateHit(
                        last, DatePrecision.DAY, DateTag.EXPIRY,
                        "${p.date} +$months${if (months >= 12 && months % 12 == 0) "年" else "个月"} 推算",
                    )
                )
            }
        }

        // 自动判定
        var auto: LocalDate? = null
        var note = ""
        val knownProd = production.maxByOrNull { it.date }?.date

        if (expiry.isNotEmpty()) {
            auto = expiry.maxByOrNull { it.date }?.date
            note = "依据「有效期 / 失效日期」标注" + if (months != null) "及保质期推算" else ""
        } else {
            val pool = (production + others).map { it.date }.distinct().sorted()
            val future = if (knownProd != null) {
                pool.filter { it > knownProd && it.isWithin(knownProd, 15) }
            } else {
                pool
            }
            if (future.isNotEmpty()) {
                auto = future.maxOrNull()
                note = if (knownProd != null) "图中晚于生产日期($knownProd)的最晚日期" else "图中识别到的最晚日期"
            } else if (knownProd != null) {
                val m = months ?: 24
                auto = knownProd.plusMonths(m.toLong()).let { YearMonth.from(it).atEndOfMonth() }
                note = "仅有生产日期,按默认 $m 个月推算"
            }
        }

        // 约束: auto 必须晚于已知生产日期,否则视为 OCR 错位,降级改用更晚的识别日期
        if (auto != null && knownProd != null && !auto.isAfter(knownProd)) {
            val alt = others.map { it.date }
                .filter { it.isAfter(knownProd) && it.isWithin(knownProd, 15) }
                .maxOrNull()
            if (alt != null) {
                auto = alt
                note = "关键词日期早于生产日期,改用晚于生产日期的识别日期"
            }
        }

        return DateAnalysis(production, expiry, others, auto, note)
    }

    // ---- 对外兼容 / 便捷方法 ----

    fun parseAny(text: String): LocalDate? =
        analyze(text).run { autoExpiry ?: production.firstOrNull()?.date }

    fun extractExpiry(text: String): LocalDate? = analyze(text).autoExpiry

    fun extractProductionDate(text: String): LocalDate? =
        analyze(text).production.maxByOrNull { it.date }?.date

    fun extractShelfLifeMonths(text: String): Int? {
        val m = shelfLife.matcher(text)
        if (!m.find()) return null
        val n = m.group(1).toIntOrNull() ?: return null
        val unit = m.group(2) ?: "个月"
        return if (unit.startsWith("年")) n * 12 else n
    }

    fun extractExpiryWithShelfLife(text: String): LocalDate? = analyze(text).autoExpiry

    /**
     * 启发式提取药品名称(保留原逻辑,仅作兜底预填)。
     */
    fun extractDrugName(lines: List<String>): String? {
        val noise = setOf(
            "有效期", "生产日期", "保质期", "批准文号", "国药准字", "生产企业",
            "地址", "电话", "执行标准", "规格", "用法用量", "不良反应",
            "禁忌", "贮藏", "包装", "条形码", "生产", "进口", "总经销",
        )
        return lines.asSequence()
            .map { it.trim() }
            .filter { it.length in 2..30 }
            .filter { !it.contains(Regex("""\d{4}[.\-/年]\d""")) }
            .filter { !noise.any { n -> it.contains(n) } }
            .filter { it.any { c -> c.isLetter() } }
            .maxByOrNull { it.length }
    }

    // ---- 内部 ----

    private fun LocalDate.isWithin(from: LocalDate, years: Long): Boolean =
        !this.isBefore(from) && !this.isAfter(from.plusYears(years))

    private fun extractLineDates(line: String): List<Triple<LocalDate, DatePrecision, String>> {
        val res = mutableListOf<Triple<LocalDate, DatePrecision, String>>()

        val fm = fullDate.matcher(line)
        while (fm.find()) {
            makeDate(fm.group(1), fm.group(2), fm.group(3))?.let {
                res.add(Triple(it, DatePrecision.DAY, fm.group(0)))
            }
        }
        if (res.isNotEmpty()) return res

        val flm = flatDate.matcher(line)
        while (flm.find()) {
            makeDate(flm.group(1), flm.group(2), flm.group(3))?.let {
                res.add(Triple(it, DatePrecision.DAY, flm.group(0)))
            }
        }
        if (res.isNotEmpty()) return res

        val mm = monthDate.matcher(line)
        while (mm.find()) {
            buildMonth(mm.group(1), mm.group(2))?.let {
                res.add(Triple(it, DatePrecision.MONTH, mm.group(0)))
            }
        }
        if (res.isNotEmpty()) return res

        val ym = yearDate.matcher(line)
        while (ym.find()) {
            val y = ym.group(1).toIntOrNull() ?: continue
            if (y in 2000..2100) {
                res.add(Triple(LocalDate.of(y, 12, 31), DatePrecision.YEAR, ym.group(0)))
            }
        }
        return res
    }

    private fun buildMonth(y: String?, m: String?): LocalDate? {
        val yy = y?.toIntOrNull() ?: return null
        val mm = m?.toIntOrNull() ?: return null
        if (yy !in 2000..2100 || mm !in 1..12) return null
        return YearMonth.of(yy, mm).atEndOfMonth()
    }

    /**
     * 构造日期,带 OCR 数字容错: 月/日非法时,对 0↔8/1↔7/3↔9/5↔6 做单字符替换重试。
     */
    private fun makeDate(y: String?, m: String?, d: String?): LocalDate? {
        val yy = y?.toIntOrNull() ?: return null
        if (yy !in 2000..2100) return null
        val ms = m ?: return null
        val ds = d ?: "01"
        tryBuild(yy, ms, ds)?.let { return it }
        for (mv in singleCharVariants(ms)) {
            for (dv in singleCharVariants(ds)) {
                tryBuild(yy, mv, dv)?.let { return it }
            }
        }
        return null
    }

    private fun tryBuild(yy: Int, ms: String, ds: String): LocalDate? = runCatching {
        val dt = LocalDate.of(yy, ms.toInt(), ds.toInt())
        if (dt.year in 2000..2100) dt else null
    }.getOrNull()

    /** 生成「原串 + 每个字符替换为易混淆字符」的候选(每次只改一位,数量可控)。 */
    private fun singleCharVariants(s: String): List<String> {
        val out = mutableListOf(s)
        for (i in s.indices) {
            val alt = confusable[s[i]] ?: continue
            for (c in alt) {
                val v = s.substring(0, i) + c + s.substring(i + 1)
                if (v !in out) out.add(v)
            }
        }
        return out
    }
}
