package com.example.medexpiry.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExpiryCheckerTest {

    private val today = LocalDate.of(2026, 11, 23)

    @Test
    fun `opened eye drops expire before the printed date`() {
        // 包装到 2027-01-31，但 2026-10-01 开封 → 10-29 起不可用
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2027, 1, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "eye_drop",
            today = today,
        )
        assertEquals(ExpiryBasis.OPENED, info.basis)
        assertEquals(LocalDate.of(2026, 10, 29), info.effectiveExpiry)
        assertEquals(ExpiryStatus.EXPIRED, info.status)
        assertEquals(-25L, info.daysLeft)
    }

    @Test
    fun `printed date still wins when it is earlier than the opening rule`() {
        // 开封才 3 天，但包装 5 天后就到期 → 以包装为准
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2026, 11, 28),
            openedAt = LocalDate.of(2026, 11, 20),
            dosageFormId = "eye_drop",
            today = today,
        )
        assertEquals(ExpiryBasis.PACKAGING, info.basis)
        assertEquals(LocalDate.of(2026, 11, 28), info.effectiveExpiry)
        assertEquals(ExpiryStatus.SOON, info.status)
        assertEquals(5L, info.daysLeft)
    }

    @Test
    fun `unopened medicine only uses the printed date`() {
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 3, 31),
            openedAt = null,
            dosageFormId = "eye_drop",
            today = today,
        )
        assertEquals(ExpiryBasis.PACKAGING, info.basis)
        assertEquals(null, info.budExpiry)
        assertEquals(ExpiryStatus.OK, info.status)
    }

    @Test
    fun `tablet keeps the printed date even when an opening date exists`() {
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2027, 6, 30),
            openedAt = LocalDate.of(2026, 1, 1),
            dosageFormId = "tablet",
            today = today,
        )
        assertEquals(ExpiryBasis.PACKAGING, info.basis)
        assertEquals(ExpiryStatus.OK, info.status)
    }

    @Test
    fun `expiring exactly today counts as expired`() {
        val info = ExpiryChecker.evaluate(packagingExpiry = LocalDate.of(2026, 11, 23), today = today)
        assertEquals(ExpiryStatus.EXPIRED, info.status)
        assertEquals(0L, info.daysLeft)
    }

    @Test
    fun `lead day boundary is inclusive`() {
        val exactly = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2026, 11, 30), today = today, leadDays = 7,
        )
        assertEquals(ExpiryStatus.SOON, exactly.status)
        val beyond = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2026, 12, 1), today = today, leadDays = 7,
        )
        assertEquals(ExpiryStatus.OK, beyond.status)
    }

    @Test
    fun `legacy helpers still behave`() {
        assertEquals(ExpiryStatus.SOON, ExpiryChecker.status(LocalDate.of(2026, 11, 25), today))
        assertEquals(ExpiryStatus.EXPIRED, ExpiryChecker.status(LocalDate.of(2026, 11, 1), today))
        assertEquals(ExpiryStatus.OK, ExpiryChecker.status(LocalDate.of(2027, 1, 1), today))
        assertEquals(-22L, ExpiryChecker.daysLeft(LocalDate.of(2026, 11, 1), today))
    }

    // ---- 自定义开封停用日期（v1.2.0） ----

    @Test
    fun `custom bud date overrides the dosage form rule`() {
        // 眼药水规则是 28 天（10-29），但药房标签写"到 11-10"
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2027, 3, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "eye_drop",
            customBudDate = LocalDate.of(2026, 11, 10),
            today = today,
        )
        assertEquals(LocalDate.of(2026, 11, 10), info.budExpiry)
        assertEquals(ExpiryBasis.CUSTOM, info.basis)
        assertTrue(info.isCustomBud)
        assertEquals(LocalDate.of(2026, 11, 10), info.effectiveExpiry)
    }

    @Test
    fun `custom bud date also works when the dosage form has no rule`() {
        // 片剂没有开封规则，但药师给了具体日期
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 11, 1),
            dosageFormId = "tablet",
            customBudDate = LocalDate.of(2026, 12, 15),
            today = today,
        )
        assertEquals(ExpiryBasis.CUSTOM, info.basis)
        assertEquals(LocalDate.of(2026, 12, 15), info.effectiveExpiry)
    }

    @Test
    fun `custom bud date is ignored when the medicine is not opened`() {
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = null,
            dosageFormId = "eye_drop",
            customBudDate = LocalDate.of(2026, 12, 15),
            today = today,
        )
        assertNull(info.budExpiry)
        assertFalse(info.isCustomBud)
        assertEquals(ExpiryBasis.PACKAGING, info.basis)
    }

    @Test
    fun `packaging still wins when it is earlier than a custom bud date`() {
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2026, 11, 25),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "eye_drop",
            customBudDate = LocalDate.of(2027, 6, 30),
            today = today,
        )
        assertEquals(LocalDate.of(2027, 6, 30), info.budExpiry)
        assertTrue(info.isCustomBud)
        assertEquals(ExpiryBasis.PACKAGING, info.basis)
        assertEquals(LocalDate.of(2026, 11, 25), info.effectiveExpiry)
    }

    // ---- 自定义「开封后可用天数」（v1.3.0）：其他剂型用 ----

    @Test
    fun `custom days are counted from the opening date`() {
        // 「其他」剂型没有默认规则，用户填 14 天 → 10-01 开封，10-15 停用
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "other",
            customBudDays = 14,
            today = today,
        )
        assertEquals(LocalDate.of(2026, 10, 15), info.budExpiry)
        assertEquals(14, info.customDays)
        assertEquals(ExpiryBasis.CUSTOM, info.basis)
        assertEquals(ExpiryStatus.EXPIRED, info.status)
    }

    @Test
    fun `custom days move with the opening date`() {
        // 同样的 30 天，开封日期改一天，停用日期也跟着改一天
        val base = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 11, 1),
            dosageFormId = "other",
            customBudDays = 30,
            today = today,
        )
        val shifted = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 11, 2),
            dosageFormId = "other",
            customBudDays = 30,
            today = today,
        )
        assertEquals(LocalDate.of(2026, 12, 1), base.budExpiry)
        assertEquals(LocalDate.of(2026, 12, 2), shifted.budExpiry)
    }

    @Test
    fun `custom days override a dosage form rule even when longer`() {
        // 药师说 60 天，就按 60 天（自定义优先），界面另有"比默认更宽松"提醒
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "eye_drop",
            customBudDays = 60,
            today = today,
        )
        assertEquals(LocalDate.of(2026, 11, 30), info.budExpiry)
        assertEquals(ExpiryBasis.CUSTOM, info.basis)
    }

    @Test
    fun `custom days are ignored when not opened or not positive`() {
        val notOpened = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = null,
            dosageFormId = "other",
            customBudDays = 14,
            today = today,
        )
        assertNull(notOpened.budExpiry)
        assertFalse(notOpened.isCustomBud)

        val zero = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "other",
            customBudDays = 0,
            today = today,
        )
        assertNull(zero.budExpiry)
        assertEquals(ExpiryBasis.PACKAGING, zero.basis)
    }

    @Test
    fun `custom days win over a legacy custom date`() {
        val info = ExpiryChecker.evaluate(
            packagingExpiry = LocalDate.of(2028, 1, 31),
            openedAt = LocalDate.of(2026, 10, 1),
            dosageFormId = "other",
            customBudDate = LocalDate.of(2027, 3, 1),
            customBudDays = 10,
            today = today,
        )
        assertEquals(LocalDate.of(2026, 10, 11), info.budExpiry)
        assertEquals(10, info.customDays)
    }
}
