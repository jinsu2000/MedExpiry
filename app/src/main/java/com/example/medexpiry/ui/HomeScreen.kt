package com.example.medexpiry.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.reminder.SettingsStore
import com.example.medexpiry.ui.viewmodel.DrugViewModel
import com.example.medexpiry.util.BudRules
import com.example.medexpiry.util.ExpiryBasis
import com.example.medexpiry.util.ExpiryChecker
import com.example.medexpiry.util.ExpiryInfo
import com.example.medexpiry.util.ExpiryStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * 首页。
 *
 * 与 v1 的差别（都来自"长者 App 设计准则"）：
 * 1. 不再用 FAB + 下拉菜单（三层点击），改成页面上**一个占满宽度的大按钮**；
 * 2. 使用说明（原"这盒药还能吃吗？"大卡片）收进顶栏，变成「设置」左侧的说明图标（LO5）；
 * 3. 每张卡同时显示**包装有效期**与**开封后期限**，并标明以哪个为准；
 * 4. 状态用图标 + 文字 + 容器色，不只靠颜色区分。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: DrugViewModel,
    onScan: () -> Unit,
    onDetail: (Long) -> Unit,
    onSettings: () -> Unit,
    onManual: () -> Unit,
    onEducation: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drugs by vm.drugs.collectAsState()
    val query by vm.query.collectAsState()
    val today = LocalDate.now()
    // 首次启动的一次性说明：把"不替代药师""照片不上传""不猜日期"三件事先说清楚
    var showDisclaimer by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!SettingsStore.isDisclaimerSeen(context)) showDisclaimer = true
    }
    val sorted = drugs.sortedBy { info(drug = it, today = today).effectiveExpiry }
    val expiredCount = sorted.count { it.disposedAt == null && info(it, today).status == ExpiryStatus.EXPIRED }
    val soonCount = sorted.count { it.disposedAt == null && info(it, today).status == ExpiryStatus.SOON }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("药品保质期") },
                actions = {
                    // 存药常识：点开仍是原来那页（先在药盒上找日期 → 怎么读三行字 → 开封后能放多久 → 过期药怎么处理），
                    // 只是入口从首页大卡片收进顶栏。图标必须带描述，否则读屏只会念"按钮"。
                    IconButton(onClick = onEducation) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "存药常识",
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    TextButton(onClick = onSettings, modifier = Modifier.focusRing(RoundedCornerShape(20.dp))) { Text("设置") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Button(
                        onClick = onScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .focusRing(RoundedCornerShape(28.dp)),
                    ) { Text("拍药盒", style = MaterialTheme.typography.titleMedium) }
                    TextButton(
                        onClick = onManual,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRing(RoundedCornerShape(20.dp)),
                    ) { Text("手动录入") }
                }

                if (sorted.isNotEmpty()) {
                    item {
                        Text(
                            buildString {
                                if (expiredCount > 0) append("$expiredCount 盒已过期")
                                if (expiredCount > 0 && soonCount > 0) append(" · ")
                                if (soonCount > 0) append("$soonCount 盒临期")
                                if (isEmpty()) append("共 ${sorted.size} 盒，暂无过期")
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = vm::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        // placeholder 不能当标签：输入后它就消失了，读屏也读不到字段名
                        label = { Text("搜索药名") },
                        placeholder = { Text("按药名搜索") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                    )
                }

                if (sorted.isEmpty()) {
                    item {
                        Text(
                            "还没有记录。点上面的「拍药盒」，对准药盒上的有效期拍一张。",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    items(sorted, key = { it.id }) { drug ->
                        DrugCard(drug = drug, today = today, onClick = { onDetail(drug.id) })
                    }
                    item {
                        TextButton(
                            onClick = { shareList(context, sorted, today) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRing(RoundedCornerShape(20.dp)),
                        ) { Text("生成清单，发给家人") }
                    }
                }
            }
        }
    }

    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            title = { Text("提示") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. 本应用只提醒期限，不提供诊断、剂量或停药建议，不能替代药师与医生。")
                    Text("2. 药盒照片只在手机里用于当次识别，不上传、不保存。")
                    Text("3. 无法识别时会请您重拍，不会替您猜日期。")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDisclaimer = false
                    scope.launch { SettingsStore.setDisclaimerSeen(context) }
                }) { Text("知道了") }
            },
        )
    }
}

private fun info(drug: Drug, today: LocalDate): ExpiryInfo = ExpiryChecker.evaluate(
    packagingExpiry = drug.expiryDate,
    openedAt = drug.openedAt,
    dosageFormId = drug.dosageForm,
    customBudDate = drug.customBudDate,
    customBudDays = drug.customBudDays,
    today = today,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrugCard(drug: Drug, today: LocalDate, onClick: () -> Unit) {
    val info = info(drug, today)
    val disposed = drug.disposedAt != null
    val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    // 状态用左侧色条 + 徽章 + 文字三重表达；卡片本身用白底，
    // 否则徽章的容器色会和卡片底色相同，视觉上"消失"
    val accent = when {
        disposed -> MaterialTheme.colorScheme.outline
        info.status == ExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.error
        info.status == ExpiryStatus.SOON -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }
    Card(
        onClick = onClick,
        // 整卡合并为一条语义：TalkBack 一次读完药名、两个日期与状态
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .focusRing(RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        // 卡片描边：WCAG 1.4.11 要求 UI 组件与相邻背景 ≥ 3:1。
        // 用 outline（约 4.44:1）而不是 outlineVariant（约 1.66:1）
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    drug.name,
                    style = MaterialTheme.typography.titleMedium,
                    // 不限制行数：系统字号放大到 200% 时，药名是这张卡最不能省的信息
                    textDecoration = if (disposed) TextDecoration.LineThrough else null,
                )
                Text(
                    "包装至 ${drug.expiryDate.format(fmt)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (info.budExpiry != null) {
                    val budText = buildString {
                        append("开封后至 ${info.budExpiry.format(fmt)}")
                        if (info.isCustomBud) append("·自定义")
                        if (info.basis == ExpiryBasis.OPENED || info.basis == ExpiryBasis.CUSTOM) {
                            append("（以此为准）")
                        }
                    }
                    Text(budText, style = MaterialTheme.typography.bodyMedium)
                }
                if (disposed) {
                    Text("已处理", style = MaterialTheme.typography.bodyMedium)
                } else {
                    drug.dosageForm?.let {
                        Text(BudRules.labelFor(it), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
                Spacer(Modifier.width(8.dp))
                if (!disposed) {
                    StatusBadge(status = info.status, days = info.daysLeft)
                }
            }
        }
    }
}

/**
 * 状态徽章：图标 + 文字双通道，用 M3 的 container/onContainer 配色对，
 * 避免"同色透明底 + 同色文字"那种对比度不足的做法。
 */
@Composable
private fun StatusBadge(status: ExpiryStatus, days: Long) {
    val (container, content) = when (status) {
        ExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer to
            MaterialTheme.colorScheme.onErrorContainer
        ExpiryStatus.SOON -> MaterialTheme.colorScheme.tertiaryContainer to
            MaterialTheme.colorScheme.onTertiaryContainer
        ExpiryStatus.OK -> MaterialTheme.colorScheme.secondaryContainer to
            MaterialTheme.colorScheme.onSecondaryContainer
    }
    val icon = when (status) {
        ExpiryStatus.EXPIRED -> Icons.Filled.Error
        ExpiryStatus.SOON -> Icons.Filled.Schedule
        ExpiryStatus.OK -> Icons.Filled.CheckCircle
    }
    val label = when (status) {
        ExpiryStatus.EXPIRED -> "已过期"
        ExpiryStatus.SOON -> "剩 $days 天"
        ExpiryStatus.OK -> "剩 $days 天"
    }

    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, content.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** 生成一份可发给家人的纯文本清单（照顾者场景的最小实现，不需要联网） */
private fun shareList(context: android.content.Context, drugs: List<Drug>, today: LocalDate) {
    val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    val text = buildString {
        appendLine("药品清单（${today.format(fmt)}）")
        appendLine()
        for (d in drugs) {
            val i = info(d, today)
            append("• ${d.name}")
            append("｜包装至 ${d.expiryDate.format(fmt)}")
            i.budExpiry?.let {
                append("｜开封后至 ${it.format(fmt)}")
                if (i.isCustomBud) append("（自定义）")
            }
            when {
                d.disposedAt != null -> append("｜已处理")
                i.status == ExpiryStatus.EXPIRED -> append("｜已过期")
                i.status == ExpiryStatus.SOON -> append("｜还剩 ${i.daysLeft} 天")
            }
            appendLine()
        }
        appendLine()
        append("由「药品保质期」App 生成，仅作提醒参考，不替代药师意见。")
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "把清单发给家人"))
}
