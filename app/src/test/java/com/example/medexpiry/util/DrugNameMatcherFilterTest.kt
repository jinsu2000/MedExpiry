package com.example.medexpiry.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrugNameMatcherFilterTest {

    @Test
    fun `filters noise lines from ocr result`() {
        val input = listOf(
            "国药准字Z2003009",
            "外用应急软膏\"",
            "WAI YONG YING JI RUAN GAO",
            "消肿，止痛,抗感染,促进伤口愈合。用",
            "1-1度烫伤,手足皲裂及小面积轻度控伤。",
            "威海华洋药业有限公司",
            "158/8",
            "外用应急软膏外",
            "WAT YONG YING 1 RUAN GAO",
            "6.人要",
        )

        val out = DrugNameMatcher.filterPlausibleLines(input)

        // 药名行保留，结尾引号被清掉
        assertTrue(out.any { it == "外用应急软膏" })
        // 噪声行全部过滤
        assertFalse(out.any { it.contains("国药准字") })
        assertFalse(out.any { it.contains("有限公司") })
        assertFalse(out.any { it.contains("烫伤") })
        assertFalse(out.any { it.contains("WAI YONG") || it.contains("WAT YONG") })
        assertFalse(out.any { it == "158/8" })
        // 结果数量受控
        assertTrue(out.size <= 3)
    }
}
