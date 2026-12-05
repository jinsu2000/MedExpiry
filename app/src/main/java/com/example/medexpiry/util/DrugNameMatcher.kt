package com.example.medexpiry.util

import android.content.Context

/**
 * 药品名称「自动核对」：把 OCR 识别出的文字与药品名词库做模糊匹配，
 * 返回按相似度排序的候选药名，交由人工确认。
 *
 * 词库来源：
 *  1) assets/drug_names.txt —— 内置常用药名（中英文，万级规模）；
 *  2) 调用方传入的历史药名（本地库里已录入过的名称）。
 *
 * 匹配策略：
 *  - 先判包含关系：药名完整出现在识别文本里得分最高；
 *  - 否则用字符 bigram 的 Dice 系数，可容忍 OCR 的个别错字/缺字。
 *
 * 性能：词库上万条，直接全量比对会有明显耗时，因此预先为词条建立
 * bigram 倒排索引，匹配时先用「共享 bigram 数量」筛掉绝大多数不相关词条，
 * 只对少量候选做精确打分。
 */
object DrugNameMatcher {

    /** 低于该相似度不进入候选，避免噪声刷屏 */
    const val THRESHOLD = 0.42f

    /** 明显不是药名的行（批准文号、厂家、功效说明等） */
    private val noiseWords = listOf(
        "国药准字", "批准文号", "生产企业", "有限公司", "药业", "制药",
        "有效期", "生产日期", "保质期", "产品批号", "批号", "规格",
        "用法用量", "用法与用量", "功能主治", "功能与主治", "适应症", "主治",
        "不良反应", "禁忌", "注意事项", "贮藏", "成分", "性状", "包装",
        "执行标准", "说明书", "请仔细阅读", "注册证", "医疗器械",
        "电话", "地址", "邮编",
    )

    /**
     * 过滤 OCR 行，只保留「看起来是药名」的行，避免人工选取列表被
     * 批准文号、厂家、功效说明、拼音串、编号等噪声淹没。
     */
    fun filterPlausibleLines(lines: List<String>, limit: Int = 8): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in lines) {
            val s = raw.trim().trim('“', '”', '"', '。', '，', ',', '；', ';', ':', '：')
            if (s.length !in 2..20) continue
            if (s.first().isDigit()) continue                       // 编号 / 剂量开头
            if (noiseWords.any { s.contains(it) }) continue
            if (s.none { c -> c.isLetter() }) continue              // 纯数字
            if (s.any { c -> c == '/' || c == '#' || c == '\\' }) continue  // 158/8 之类

            val cjk = s.count { c -> c in '\u4e00'..'\u9fa5' }
            if (cjk >= 2) {
                if (s.length > 14) continue                         // 功效说明通常很长
            } else {
                val words = s.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (words.size > 4) continue                        // 中文拼音串（WAI YONG...）
                if (s.length > 25) continue
            }
            out.add(s)
            if (out.size >= limit) break
        }
        return out.toList()
    }

    data class Candidate(
        val value: String,
        val score: Float,
        /** true=来自内置/历史词库（自动核对结果）；false=直接取自识别文本 */
        val fromDict: Boolean,
    )

    /**
     * 词典索引。
     * @param display 词库原始写法（用于展示与回填）
     * @param norm    归一化后的词条（去掉标点空白）
     * @param bigrams 每个词条的 bigram 集合
     * @param inverted bigram -> 含该 bigram 的词条下标
     */
    private class DictIndex(
        val display: List<String>,
        val norm: List<String>,
        val bigrams: List<Set<String>>,
        val inverted: Map<String, IntArray>,
    )

    @Volatile
    private var cached: DictIndex? = null

    /** 读取内置药名词库（结果缓存，重复调用不会重复读文件） */
    fun loadDictionary(context: Context): List<String> = ensureLoaded(context).display

    private fun ensureLoaded(context: Context): DictIndex {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return@synchronized it }
            val list = ArrayList<String>()
            runCatching {
                context.assets.open("drug_names.txt").bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val t = line.trim()
                        if (t.isNotBlank() && t.length >= 2) list.add(t)
                    }
                }
            }
            val idx = build(list.distinct())
            cached = idx
            idx
        }
    }

    /** 为词条建立 bigram 倒排索引 */
    private fun build(dict: List<String>): DictIndex {
        val display = ArrayList<String>(dict.size)
        val norm = ArrayList<String>(dict.size)
        val bigrams = ArrayList<Set<String>>(dict.size)

        for (d in dict) {
            val n = normalize(d)
            if (n.length < 2) continue          // 单字无法构成 bigram，跳过
            display.add(d)
            norm.add(n)
            bigrams.add(n.windowed(2).toHashSet())
        }

        val tmp = HashMap<String, ArrayList<Int>>()
        for (i in bigrams.indices) {
            for (g in bigrams[i]) {
                tmp.getOrPut(g) { ArrayList() }.add(i)
            }
        }
        val inverted = HashMap<String, IntArray>(tmp.size)
        for ((g, list) in tmp) inverted[g] = list.toIntArray()

        return DictIndex(display, norm, bigrams, inverted)
    }

    /** 取与 dict 对应的索引；若命中缓存实例则直接复用，否则临时构建 */
    private fun takeIndex(dict: List<String>): DictIndex {
        cached?.let { if (it.display === dict) return it }
        return build(dict)
    }

    /**
     * @param lines      OCR 识别出的文本行
     * @param dict       内置词库（来自 loadDictionary）
     * @param extraNames 补充词库（历史录入的药名）
     * @param limit      最多返回候选数
     */
    fun match(
        lines: List<String>,
        dict: List<String>,
        extraNames: Collection<String> = emptyList(),
        limit: Int = 12,
    ): List<Candidate> {
        val cleaned = lines.map { normalize(it) }.filter { it.length >= 2 }
        if (cleaned.isEmpty()) return emptyList()

        val index = takeIndex(dict)
        val out = ArrayList<Candidate>()

        // 第一步：倒排索引预筛选，只保留与识别文本共享足够 bigram 的词条
        val hits = IntArray(index.norm.size)
        for (line in cleaned) {
            val lineBigrams = line.windowed(2).toHashSet()
            for (g in lineBigrams) {
                val arr = index.inverted[g] ?: continue
                for (i in arr) hits[i]++
            }
        }

        // 第二步：对候选精确打分
        for (i in hits.indices) {
            val shared = hits[i]
            if (shared <= 0) continue
            // 至少共享 2 个 bigram，或覆盖词条自身 bigram 的 34%
            val need = maxOf(2, (index.bigrams[i].size * 0.34f).toInt())
            if (shared < need) continue
            var best = 0f
            for (line in cleaned) {
                val s = scorePair(index.norm[i], line)
                if (s > best) best = s
            }
            if (best >= THRESHOLD) out.add(Candidate(index.display[i], best, true))
        }

        // 历史录入药名：数量少，直接遍历
        val dictSet = index.display.toHashSet()
        for (h in extraNames) {
            val hn = normalize(h)
            if (hn.length < 2 || h in dictSet) continue
            var best = 0f
            for (line in cleaned) {
                val s = scorePair(hn, line)
                if (s > best) best = s
            }
            if (best >= THRESHOLD) out.add(Candidate(h, best, false))
        }

        return out.sortedByDescending { it.score }.take(limit)
    }

    /** 单个药名与单行识别文本的相似度 0~1 */
    private fun scorePair(a: String, b: String): Float {
        if (a == b) return 1f
        val (long, short) = if (a.length >= b.length) a to b else b to a
        // 短串完整出现在长串里：认为命中，按长度差轻微惩罚（OCR 行常带多余前后缀）
        if (long.contains(short)) {
            return 0.80f + 0.19f * (short.length.toFloat() / long.length)
        }
        return dice(windowed(a), b)
    }

    /** 字符 bigram 的 Dice 系数，对 OCR 错字/缺字较稳健 */
    private fun dice(a: Set<String>, b: String): Float {
        if (a.isEmpty() || b.length < 2) return 0f
        val bList = b.windowed(2)
        val counts = HashMap<String, Int>()
        for (g in bList) counts[g] = (counts[g] ?: 0) + 1
        var inter = 0
        for (g in a) {
            val c = counts[g] ?: 0
            if (c > 0) {
                inter++
                counts[g] = c - 1
            }
        }
        return 2f * inter / (a.size + bList.size)
    }

    private fun windowed(s: String): Set<String> =
        if (s.length < 2) emptySet() else s.windowed(2).toHashSet()

    /** 去掉空白与标点，只保留中文/字母/数字，降低 OCR 噪声影响 */
    private val noiseRegex = Regex("[^一-龥A-Za-z0-9]")

    fun normalize(s: String): String = noiseRegex.replace(s.trim(), "")
}
