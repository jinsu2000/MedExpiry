package com.example.medexpiry.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.medexpiry.ui.viewmodel.ManualEntryViewModel
import com.example.medexpiry.util.BudRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.focusable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.imePadding

/**
 * 手动录入 / 编辑。
 *
 * 与 v1 的差别：多了剂型与开封日期（决定"开封后使用期限"），且当 [editingId] 非空时
 * 用同一张表单做编辑——录错一个字不必删掉重拍。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryScreen(
    vm: ManualEntryViewModel,
    editingId: Long?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val isEditing = editingId != null

    var name by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf("") }
    var manufacturer by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf<LocalDate?>(null) }
    var dosageFormId by remember { mutableStateOf<String?>(null) }
    var openedAt by remember { mutableStateOf<LocalDate?>(null) }
    var customDaysInput by remember { mutableStateOf("") }
    var focusDays by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showOpenedPicker by remember { mutableStateOf(false) }
    var showFormMenu by remember { mutableStateOf(false) }
    var triedSave by remember { mutableStateOf(false) }
    val daysFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }
    // D-01：错误提示本身可聚焦，校验失败时把焦点移过去，读屏一定会念
    val errorFocus = remember { FocusRequester() }
    val daysErrorFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val formScroll = rememberScrollState()
    val fmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }

    LaunchedEffect(editingId) {
        if (editingId != null) {
            vm.load(editingId)?.let { d ->
                name = d.name
                batch = d.batchNo.orEmpty()
                manufacturer = d.manufacturer.orEmpty()
                note = d.note.orEmpty()
                expiry = d.expiryDate
                dosageFormId = d.dosageForm
                openedAt = d.openedAt
                // 新字段优先；旧版只有固定日期时，换算成"开封后几天"
                customDaysInput = d.customBudDays?.toString()
                    ?: d.customBudDate?.let { fixed ->
                        d.openedAt?.let { java.time.temporal.ChronoUnit.DAYS.between(it, fixed) }
                            ?.takeIf { it > 0 }?.toString()
                    }
                    ?: ""
                opened = d.openedAt != null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "编辑药品" else "手动录入") },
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
                .imePadding()
                .verticalScroll(formScroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(nameFocus)
                    .semantics {
                        if (triedSave && name.isBlank()) error("药名不能为空")
                    },
                label = { Text("药品名称（必填）") },
                singleLine = true,
                isError = triedSave && name.isBlank(),
                supportingText = if (triedSave && name.isBlank()) {
                    { Text("药名不能为空") }
                } else null,
            )

            Button(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRing(RoundedCornerShape(20.dp)),
            ) {
                Text(expiry?.format(fmt) ?: "选择包装上的有效期（必填）")
            }

            // 剂型 → 决定开封后可用天数
            Text("剂型（可选，决定开封后能用多久）", style = MaterialTheme.typography.bodyMedium)
            Box {
                OutlinedButton(
                    onClick = { showFormMenu = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { stateDescription = if (showFormMenu) "已展开" else "已折叠" }
                        .focusRing(RoundedCornerShape(20.dp)),
                ) {
                    Text(
                        dosageFormId?.let { BudRules.labelFor(it) } ?: "未选择（按包装有效期判断）"
                    )
                }
                DropdownMenu(
                    expanded = showFormMenu,
                    onDismissRequest = { showFormMenu = false },
                ) {
                    for (form in BudRules.selectable) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    form.label + if (form.days != null) "（开封后 ${form.days} 天）" else ""
                                )
                            },
                            onClick = {
                                dosageFormId = form.id
                                showFormMenu = false
                                if (form.id != BudRules.DosageForm.OTHER.id) {
                                    // 切回有规则的剂型：清掉隐藏的自定义天数
                                    customDaysInput = ""
                                } else {
                                    // 选「其他」：没有默认天数，让用户直接填天数
                                    if (openedAt == null) {
                                        opened = true
                                        openedAt = LocalDate.now()
                                    }
                                    focusDays = true
                                }
                            },
                        )
                    }
                }
            }
            dosageFormId?.let {
                Text(BudRules.basisFor(it), style = MaterialTheme.typography.bodySmall)
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = opened,
                        role = Role.Switch,
                        onValueChange = { value ->
                            opened = value
                            openedAt = if (value) (openedAt ?: LocalDate.now()) else null
                        },
                    )
                    .focusRing(RoundedCornerShape(12.dp))
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("这盒药已经开封了吗？", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = opened, onCheckedChange = null)
            }
            if (opened) {
                OutlinedButton(
                    onClick = { showOpenedPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("开封日期：" + (openedAt?.format(fmt) ?: "请选择"))
                }

                // 只有「其他」才需要自定义：它没有默认天数，由用户填"开封后可用天数"
                if (dosageFormId == BudRules.DosageForm.OTHER.id) {
                    val days = customDaysInput.toIntOrNull()
                    OutlinedTextField(
                        value = customDaysInput,
                        onValueChange = { customDaysInput = it.filter(Char::isDigit).take(3) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(daysFocus),
                        label = { Text("开封后可用天数（必填）") },
                        supportingText = {
                            Text("药房写「开封后 14 天」就填 14；1–365 之间")
                        },
                        isError = triedSave && (days == null || days !in 1..365),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    LaunchedEffect(focusDays) {
                        if (focusDays) {
                            runCatching { daysFocus.requestFocus() }
                            focusDays = false
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (option in listOf(7, 14, 30, 60, 90)) {
                            FilterChip(
                                selected = customDaysInput == option.toString(),
                                onClick = { customDaysInput = option.toString() },
                                label = { Text("$option 天") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    if (days != null && days > 0 && openedAt != null) {
                        Text(
                            "停止使用：" + openedAt!!.plusDays(days.toLong()).format(fmt),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "药房标签写的天数优先于任何默认规则。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            OutlinedTextField(
                value = batch,
                onValueChange = { batch = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("批号（可选）") },
                singleLine = true,
            )
            OutlinedTextField(
                value = manufacturer,
                onValueChange = { manufacturer = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("生产厂家（可选）") },
                singleLine = true,
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（可选）") },
                singleLine = true,
            )

            // D-01：提示放在保存按钮上方——一出现就在视口内，阅读顺序也在按钮之前
            if (triedSave && (name.isBlank() || expiry == null)) {
                Text(
                    "请填写药品名称并选择包装上的有效期",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(errorFocus)
                        .focusable()
                        .semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            if (triedSave && opened && dosageFormId == BudRules.DosageForm.OTHER.id &&
                (customDaysInput.toIntOrNull() ?: 0) !in 1..365
            ) {
                Text(
                    "剂型为「其他」时，请填写开封后可用天数（1–365）",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(daysErrorFocus)
                        .focusable()
                        .semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }

            Button(
                onClick = {
                    triedSave = true
                    val finalOpened = if (opened) openedAt else null
                    val finalDays = if (opened && dosageFormId == BudRules.DosageForm.OTHER.id) {
                        customDaysInput.toIntOrNull()
                    } else {
                        null
                    }
                    val invalidDays = opened &&
                        dosageFormId == BudRules.DosageForm.OTHER.id &&
                        (finalDays == null || finalDays !in 1..365)
                    val missingBasics = name.isBlank() || expiry == null
                    if (missingBasics || invalidDays) {
                        // 等提示块进入组合后再请求焦点；焦点变化一定会被读屏播报
                        val target = if (missingBasics) errorFocus else daysErrorFocus
                        scope.launch {
                            delay(120)
                            // 先滚到底（提示就在按钮上方），再给提示焦点：两者都进视口
                            runCatching { formScroll.animateScrollTo(formScroll.maxValue) }
                            runCatching { target.requestFocus() }
                        }
                        return@Button
                    }
                    vm.save(
                        editingId = editingId,
                        name = name.trim(),
                        expiry = requireNotNull(expiry),
                        dosageForm = dosageFormId,
                        openedAt = finalOpened,
                        customBudDays = finalDays,
                        batchNo = batch.ifBlank { null },
                        manufacturer = manufacturer.ifBlank { null },
                        note = note.ifBlank { null },
                    ) {
                        onSaved()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRing(RoundedCornerShape(20.dp)),
            ) { Text(if (isEditing) "保存修改" else "保存") }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = expiry?.toEpochDay()?.times(86_400_000),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { ms ->
                        expiry = LocalDate.ofEpochDay(ms / 86_400_000)
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showOpenedPicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = (openedAt ?: LocalDate.now()).toEpochDay() * 86_400_000,
        )
        DatePickerDialog(
            onDismissRequest = { showOpenedPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { ms ->
                        openedAt = LocalDate.ofEpochDay(ms / 86_400_000)
                    }
                    showOpenedPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showOpenedPicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

}
