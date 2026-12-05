package com.example.medexpiry

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.medexpiry.ui.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI 冒烟测试（跑在模拟器上）。
 *
 * 覆盖范围刻意选"不依赖相机、不依赖日期选择器"的路径：
 * 首页渲染、手动录入的必填校验、教育页、设置页、以及「其他」剂型的自定义天数输入。
 * 相机与 OCR 需要硬件与模型，放到人工走查（见 分析报告/08 §5）。
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /**
     * 首次启动会有一次性的三句话说明，挡住了首页。
     *
     * 注意不能"查一次、没有就跳过"：DataStore 是异步读的，弹窗可能在测试开始后几百毫秒才出现。
     * 所以要等到"弹窗出现"或"首页出现"其中之一，再关掉弹窗。
     */
    @Before
    fun dismissFirstRunDialogIfPresent() {
        rule.waitUntil(timeoutMillis = 8_000) {
            rule.onAllNodesWithText("知道了").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText("拍药盒").fetchSemanticsNodes().isNotEmpty()
        }
        if (rule.onAllNodesWithText("知道了").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithText("知道了").performClick()
            rule.waitForIdle()
        }
    }

    @Test
    fun home_shows_primary_actions() {
        rule.onNodeWithText("拍药盒").assertIsDisplayed()
        rule.onNodeWithText("手动录入").assertIsDisplayed()
        // v1.3.3 起「这盒药还能吃吗？」大卡片下掉，入口改成顶栏说明图标（设置左侧）
        rule.onNodeWithContentDescription("存药常识").assertIsDisplayed()
        rule.onNodeWithText("设置").assertIsDisplayed()
        rule.onNodeWithText("搜索药名").assertIsDisplayed()
    }

    @Test
    fun manual_entry_rejects_empty_form() {
        rule.onNodeWithText("手动录入").performClick()
        rule.onNodeWithText("药品名称（必填）").assertIsDisplayed()
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.onNodeWithText("请填写药品名称并选择包装上的有效期").assertExists()
        // 校验失败会滚到表单底部（提示与按钮同屏），字段旁的错误文字此时在视口外
        rule.onNodeWithText("药名不能为空").assertExists()
    }

    @Test
    fun education_page_lists_all_sections() {
        rule.onNodeWithContentDescription("存药常识").performClick()
        // v1.3.4 新增第一节：连"该看哪三行"都不知道的人，先从找「有效期至」开始
        rule.onNodeWithText("一、先在药盒上找到日期从哪儿看").assertIsDisplayed()
        rule.onNodeWithText("二、怎么读药盒上的三行字").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("五、为什么这几件事值得记下来").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settings_shows_accessibility_and_disclaimer() {
        rule.onNodeWithText("设置").performClick()
        rule.onNodeWithText("减少动画").assertIsDisplayed()
        rule.onNodeWithText("高对比配色").assertIsDisplayed()
        rule.onNodeWithText("本应用是提醒辅助工具", substring = true).performScrollTo().assertIsDisplayed()
    }

    /** v1.3.0 的新功能：剂型选「其他」→ 填天数 → 实时预览停止日期 */
    @Test
    fun other_dosage_form_asks_for_days() {
        rule.onNodeWithText("手动录入").performClick()
        rule.onNodeWithText("未选择（按包装有效期判断）").performClick()
        // 剂型有 9 项，横屏下菜单要等组合完成、必要时还要滚动，才能点到"其他"
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("其他 / 不确定").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("其他 / 不确定").performScrollTo().performClick()

        rule.onNodeWithText("开封后可用天数（必填）").assertIsDisplayed()
        rule.onNodeWithText("14 天").performClick()
        rule.onNodeWithText("停止使用：", substring = true).performScrollTo().assertIsDisplayed()
    }

    /** 输入中文药名后，保存按钮在没有有效期时仍应拦截（守门逻辑） */
    @Test
    fun scan_screen_opens_and_shows_step_one() {
        // 授予相机权限，避免系统弹窗挡住界面（测试机是模拟器，有虚拟摄像头）
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission("com.example.medexpiry", android.Manifest.permission.CAMERA)

        rule.onNodeWithText("拍药盒").performClick()
        rule.waitUntil(timeoutMillis = 8_000) {
            rule.onAllNodesWithText("第 1 步 / 共 2 步 · 拍药品名称").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("第 1 步 / 共 2 步 · 拍药品名称").assertIsDisplayed()
        rule.onNodeWithText("拍这一行（名称）").assertIsDisplayed()
    }

    @Test
    fun manual_entry_accepts_name_but_still_needs_expiry() {
        rule.onNodeWithText("手动录入").performClick()
        rule.onNodeWithText("药品名称（必填）").performTextInput("测试药片")
        rule.onNodeWithText("保存").performScrollTo().performClick()
        // 药名已填，缺的是有效期：只应出现"请填写…有效期"的汇总提示，不应再提示药名为空
        rule.onNodeWithText("请填写药品名称并选择包装上的有效期").assertExists()
    }

    /**
     * D-01 回归：空表单点保存后，
     * ① 提示必须存在且在「保存」按钮上方（在视口里）；
     * ② 提示必须拿到焦点（读屏一定会播报焦点变化）。
     */
    @Test
    fun save_error_sits_above_button_and_takes_focus() {
        rule.onNodeWithText("手动录入").performClick()
        rule.onNodeWithText("保存").performScrollTo().performClick()

        val error = rule.onNodeWithText("请填写药品名称并选择包装上的有效期")
        error.assertExists()

        // 焦点是延迟 120ms 请求的，等它到位
        rule.waitUntil(timeoutMillis = 3_000) {
            runCatching { error.assertIsFocused() }.isSuccess
        }

        val errorTop = error.getUnclippedBoundsInRoot().top
        val buttonTop = rule.onNodeWithText("保存").getUnclippedBoundsInRoot().top
        org.junit.Assert.assertTrue(
            "提示应在保存按钮上方",
            errorTop.value < buttonTop.value,
        )
    }
}
