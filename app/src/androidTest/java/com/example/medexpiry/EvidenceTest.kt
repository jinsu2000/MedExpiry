package com.example.medexpiry

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import com.example.medexpiry.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * 只为两件事存在：
 *  1) 给汇报/文档留一张"校验提示在按钮上方"的截图（D-01 的视觉证据）；
 *  2) 回归 D-02：详情页脚注必须包含"照片……不上传、不保存"。
 */
@RunWith(AndroidJUnit4::class)
class EvidenceTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun capture_validation_error_state() {
        rule.onNodeWithText("手动录入").performClick()
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.waitUntil(timeoutMillis = 3_000) {
            rule.onAllNodesWithText("请填写药品名称并选择包装上的有效期")
                .fetchSemanticsNodes().isNotEmpty()
        }
        saveScreenshot("manual_entry_error.png")
    }

    @Test
    fun detail_shows_photo_not_uploaded_note() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo: DrugRepository =
            (context.applicationContext as MedExpiryApplication).container.repository
        runBlocking {
            repo.insert(
                Drug(
                    name = "硝苯地平控释片",
                    expiryDate = LocalDate.now().plusMonths(2),
                    dosageForm = "tablet",
                )
            )
        }
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("硝苯地平控释片").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodesWithText("硝苯地平控释片")[0].performClick()
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("照片只在内存里用于当次识别，不上传、不保存", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("照片只在内存里用于当次识别，不上传、不保存", substring = true)
            .performScrollTo()
            .assertExists()
    }


    private fun saveScreenshot(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "evidence",
        ).apply { mkdirs() }
        File(dir, name).outputStream().use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
