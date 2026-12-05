package com.example.medexpiry.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BudRulesTest {

    @Test
    fun `eye drop expires 28 days after opening`() {
        val opened = LocalDate.of(2026, 10, 1)
        assertEquals(LocalDate.of(2026, 10, 29), BudRules.expiryFromOpening(opened, "eye_drop"))
    }

    @Test
    fun `factory syrup expires 28 days after opening`() {
        // 2026-11-24 按证据修订：原厂含防腐剂口服液 28 天（原为 30）
        assertEquals(
            LocalDate.of(2026, 11, 28),
            BudRules.expiryFromOpening(LocalDate.of(2026, 10, 31), "syrup"),
        )
    }

    @Test
    fun `reconstituted suspension expires in 7 days`() {
        assertEquals(7, BudRules.daysFor("suspension"))
        assertEquals(
            LocalDate.of(2026, 10, 8),
            BudRules.expiryFromOpening(LocalDate.of(2026, 10, 1), "suspension"),
        )
    }

    @Test
    fun `ointment is split by container type`() {
        assertEquals(90, BudRules.daysFor("ointment"))
        assertEquals(30, BudRules.daysFor("ointment_jar"))
    }

    @Test
    fun `insulin expires 28 days after opening`() {
        assertEquals(28, BudRules.daysFor("insulin"))
    }

    @Test
    fun `tablet has no opening rule`() {
        assertNull(BudRules.daysFor("tablet"))
        assertNull(BudRules.expiryFromOpening(LocalDate.of(2026, 10, 1), "tablet"))
    }

    @Test
    fun `unknown dosage form falls back to other and has no rule`() {
        assertEquals(BudRules.DosageForm.OTHER, BudRules.DosageForm.fromId("no_such_form"))
        assertEquals(BudRules.DosageForm.OTHER, BudRules.DosageForm.fromId(null))
        assertNull(BudRules.daysFor("no_such_form"))
    }

    @Test
    fun `opening date is required for a bud expiry`() {
        assertNull(BudRules.expiryFromOpening(null, "eye_drop"))
    }

    @Test
    fun `every selectable form is resolvable by id`() {
        for (form in BudRules.selectable) {
            assertEquals(form, BudRules.DosageForm.fromId(form.id))
        }
    }
}
