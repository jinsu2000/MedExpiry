package com.example.medexpiry.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate

class DateParserTest {

    @Test
    fun `expiry keyword wins over production`() {
        val text = "生产日期 2023.01.07\n有效期至2025.08.03"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 3), a.autoExpiry)
    }

    @Test
    fun `month-only expiry uses last day of month`() {
        val text = "有效期至2025年08月"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 31), a.autoExpiry)
    }

    @Test
    fun `year-only expiry uses Dec 31`() {
        val text = "有效期至2026年"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2026, 12, 31), a.autoExpiry)
    }

    @Test
    fun `production plus shelf life computes expiry`() {
        val text = "生产日期2023.01.07 保质期24个月"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2023, 1, 7), a.production.first().date)
        assertEquals(LocalDate.of(2025, 1, 31), a.autoExpiry)
    }

    @Test
    fun `relative relation picks later date when no keyword`() {
        // 两个裸日期，无关键词：晚于生产日期者作为有效期
        val text = "2023.01.07\n2025.08.03"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 3), a.autoExpiry)
    }

    @Test
    fun `ocr digit confusion corrected month 00 to 08`() {
        // 月被误识别成 00（实际 08），容错应纠正
        val text = "有效期至2025.00.03"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 3), a.autoExpiry)
    }

    @Test
    fun `ocr digit confusion corrected day 0 to 8`() {
        val text = "有效期至2025.08.00"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 8), a.autoExpiry)
    }

    @Test
    fun `batch number is not treated as expiry`() {
        val text = "产品批号20250803 有效期至2026.12.31"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2026, 12, 31), a.autoExpiry)
    }

    @Test
    fun `flat 8 digit date parsed with year first`() {
        val text = "有效期至20250803"
        val a = DateParser.analyze(text)
        assertEquals(LocalDate.of(2025, 8, 3), a.autoExpiry)
    }

    @Test
    fun `expiry earlier than production does not crash`() {
        // 极端 OCR 错位：有效期早于生产日期，至少不崩溃且非空
        val text = "生产日期2025.08.03 有效期至2023.01.07"
        val a = DateParser.analyze(text)
        assertNotNull(a.autoExpiry)
    }
}
