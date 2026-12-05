package com.example.medexpiry

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * 造三条样本科目的数据（过期 / 临期 / 有效），供**人工看截图**时使用。
 *
 * 用法：先单独跑本类，再启动 App 截图，就能看到带真实数据的首页。
 * 不参与常规冒烟测试（不会被 AppSmokeTest 依赖），也不做断言。
 */
@RunWith(AndroidJUnit4::class)
class SeedDataTest {

    @Test
    fun seedSampleData() {
        runBlocking { seed() }
    }

    private suspend fun seed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as MedExpiryApplication
        val repo: DrugRepository = app.container.repository
        val today = LocalDate.now()

        repo.insert(
            Drug(
                name = "阿司匹林肠溶片",
                expiryDate = today.minusDays(3),
                dosageForm = "tablet",
                note = "早饭后半片",
            )
        )
        repo.insert(
            Drug(
                name = "玻璃酸钠滴眼液",
                expiryDate = today.plusMonths(8),
                dosageForm = "eye_drop",
                openedAt = today.minusDays(26),
                note = "开了快四周",
            )
        )
        repo.insert(
            Drug(
                name = "碳酸钙 D3 片",
                expiryDate = today.plusMonths(3),
                dosageForm = "tablet",
            )
        )
    }
}
