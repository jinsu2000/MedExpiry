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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import com.example.medexpiry.util.BudRules
import com.example.medexpiry.util.ExpiryBasis
import com.example.medexpiry.util.ExpiryChecker
import com.example.medexpiry.util.ExpiryStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * 药品详情。
 *
 * 与 v1 的差别：
 * 1. 可以**编辑**（录错一个字不必删掉重录）；
 * 2. 删除**可撤销**（容错原则：误删也能救回来）；
 * 3. 同时显示包装有效期与开封后期限，并说明以哪个为准、依据是什么。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrugDetailScreen(
    id: Long,
    repo: DrugRepository,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    var drug by remember { mutableStateOf<Drug?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE

    LaunchedEffect(id) { drug = repo.getById(id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("药品详情") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val d = drug
        if (d == null) {
            Text("加载中…", modifier = Modifier.padding(padding).padding(16.dp))
        } else {
            val info = ExpiryChecker.evaluate(
                packagingExpiry = d.expiryDate,
                openedAt = d.openedAt,
                dosageFormId = d.dosageForm,
                customBudDate = d.customBudDate,
                customBudDays = d.customBudDays,
                today = LocalDate.now(),
                leadDays = 7,
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(d.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    when {
                        d.disposedAt != null -> "已处理（${d.disposedAt.format(fmt)}）"
                        info.status == ExpiryStatus.EXPIRED -> "已过期"
                        info.status == ExpiryStatus.SOON -> "临期，还剩 ${info.daysLeft} 天"
                        else -> "有效，还剩 ${info.daysLeft} 天"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = when {
                        d.disposedAt != null -> MaterialTheme.colorScheme.onSurfaceVariant
                        info.status == ExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.error
                        info.status == ExpiryStatus.SOON -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                )

                Text("包装有效期至：${d.expiryDate.format(fmt)}", style = MaterialTheme.typography.bodyLarge)
                info.budExpiry?.let {
                    Text("开封后使用期限：${it.format(fmt)}", style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    "判定依据：" + when (info.basis) {
                        ExpiryBasis.OPENED -> "以「开封后使用期限」为准（它比包装有效期更早）"
                        ExpiryBasis.CUSTOM -> "以您设定的「自定义停用日期」为准"
                        ExpiryBasis.PACKAGING -> "以「包装有效期」为准"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )

                if (d.customBudDays != null || d.customBudDate != null) {
                    val stop = info.budExpiry
                    Text(
                        "停止使用日期（自定义）：" +
                            (stop?.format(fmt) ?: "—") +
                            (d.customBudDays?.let { "（开封后 $it 天）" } ?: "（旧版记录：固定日期）"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "剂型为「其他」时由您填写；优先于任何默认规则。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (d.dosageForm != null) {
                    Text("剂型：${BudRules.labelFor(d.dosageForm)}", style = MaterialTheme.typography.bodyMedium)
                    Text(BudRules.basisFor(d.dosageForm), style = MaterialTheme.typography.bodySmall)
                }
                d.openedAt?.let {
                    Text("开封日期：${it.format(fmt)}", style = MaterialTheme.typography.bodyMedium)
                }
                d.batchNo?.let { Text("批号：$it", style = MaterialTheme.typography.bodyMedium) }
                d.manufacturer?.let { Text("厂家：$it", style = MaterialTheme.typography.bodyMedium) }
                d.note?.let { Text("备注：$it", style = MaterialTheme.typography.bodyMedium) }

                OutlinedButton(
                    onClick = { onEdit(d.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRing(RoundedCornerShape(20.dp)),
                ) { Text("编辑") }

                Button(
                    onClick = { showDelete = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRing(RoundedCornerShape(20.dp)),
                ) { Text("删除记录") }

                Text(
                    "本应用只做期限提醒，不提供诊断、剂量或停药建议。照片只在内存里用于当次识别，不上传、不保存。有疑问请咨询药师或医生。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("确认删除") },
            text = { Text("确定删除「${drug?.name ?: ""}」这条记录吗？删除后可以撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = drug
                    showDelete = false
                    if (target != null) {
                        scope.launch {
                            repo.delete(target)
                            val result = snackbar.showSnackbar(
                                message = "已删除「${target.name}」",
                                actionLabel = "撤销",
                                withDismissAction = true,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                // 带原 id 重新插入，撤销后仍是同一条记录
                                repo.insert(target)
                            } else {
                                onBack()
                            }
                        }
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("取消") }
            },
        )
    }
}
