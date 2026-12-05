package com.example.medexpiry.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.medexpiry.ocr.OcrEngineProvider
import com.example.medexpiry.reminder.ReminderScheduler
import com.example.medexpiry.reminder.SettingsStore
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var leadDays by remember { mutableIntStateOf(7) }
    var notifyHour by remember { mutableIntStateOf(9) }
    var engineId by remember { mutableStateOf("mlkit") }
    var reduceMotion by remember { mutableStateOf(false) }
    var highContrast by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        leadDays = SettingsStore.getLeadDays(context)
        notifyHour = SettingsStore.getNotifyHour(context)
        engineId = SettingsStore.getOcrEngine(context)
        val a11y = SettingsStore.getAccessibility(context)
        reduceMotion = a11y.reduceMotion
        highContrast = a11y.highContrast
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---------------- 提醒 ----------------
            Text("提醒", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

            Text(
                "提前多少天提醒：$leadDays 天",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = leadDays.toFloat(),
                onValueChange = { leadDays = it.toInt() },
                valueRange = 1f..30f,
                steps = 29,
                onValueChangeFinished = {
                    // 交给协程作用域，避免在主线程 runBlocking 造成卡顿/冻结
                    scope.launch { SettingsStore.setLeadDays(context, leadDays) }
                },
            )

            Text(
                "每天几点提醒：${notifyHour.toString().padStart(2, '0')}:00",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = notifyHour.toFloat(),
                onValueChange = { notifyHour = it.toInt() },
                valueRange = 0f..23f,
                steps = 22,
                onValueChangeFinished = {
                    scope.launch {
                        SettingsStore.setNotifyHour(context, notifyHour)
                        ReminderScheduler.scheduleDaily(context, notifyHour)
                    }
                },
            )
            Text(
                "一次只发一条汇总提醒；同一盒药点过「3 天后再提醒」就不会天天弹。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            // ---------------- 显示与无障碍 ----------------
            Text("显示与无障碍", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

            SettingSwitch(
                title = "减少动画",
                subtitle = "关掉加载动画与过渡效果。容易晕动或对闪烁敏感时打开。",
                checked = reduceMotion,
                onCheckedChange = { value ->
                    reduceMotion = value
                    scope.launch { SettingsStore.setReduceMotion(context, value) }
                },
            )
            SettingSwitch(
                title = "高对比配色",
                subtitle = "白底黑字 / 黑底白字，低视力更容易看清。",
                checked = highContrast,
                onCheckedChange = { value ->
                    highContrast = value
                    scope.launch { SettingsStore.setHighContrast(context, value) }
                },
            )

            HorizontalDivider()

            // ---------------- OCR ----------------
            Text("文字识别引擎", style = MaterialTheme.typography.titleLarge)
            OcrEngineProvider.availableEngines().forEach { engine ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = engineId == engine.id,
                        enabled = engine.isConfigured,
                        onClick = {
                            engineId = engine.id
                            scope.launch {
                                SettingsStore.setOcrEngine(context, engine.id)
                                OcrEngineProvider.select(engine.id)
                            }
                        },
                    )
                    Column {
                        Text(engine.displayName, style = MaterialTheme.typography.bodyLarge)
                        if (!engine.isConfigured) {
                            Text(
                                "（待配置模型，暂不可用）",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // ---------------- 隐私与免责 ----------------
            Text("隐私与说明", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "本应用是提醒辅助工具，不提供诊断、用药剂量或停药建议，" +
                            "不能替代药师与医生的判断。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "药盒照片只在手机内存里用于当次识别，不上传、不保存；" +
                            "药单只存在这台手机上，可随时在详情页删除。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "识别失败时应用会明确提示并要求重拍，不会猜一个日期给您。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "锁屏提醒不显示药名。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // 整行一个开关：读屏只读一次，点文字也能切换
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .focusRing(RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
