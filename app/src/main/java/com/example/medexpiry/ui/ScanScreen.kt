package com.example.medexpiry.ui

import android.Manifest
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.medexpiry.ui.viewmodel.ScanState
import com.example.medexpiry.ui.viewmodel.ScanTarget
import com.example.medexpiry.ui.viewmodel.ScanViewModel
import com.example.medexpiry.util.BudRules
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.horizontalScroll
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.imePadding

/**
 * 扫码识别：分两步分别拍照
 *   1) 拍药品名称  -> 词库自动核对 / 人工选取识别文本 -> 确认
 *   2) 拍生产日期或有效期 -> 解析 -> 选剂型与是否开封 -> 保存
 *
 * 无障碍相关：每个屏幕都有可见的返回入口（安全出口），
 * 在"减少动画"开启时不显示循环进度动画。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(vm: ScanViewModel, onDone: () -> Unit, onCancel: () -> Unit) {
    val state by vm.state.collectAsState()
    val reduceMotion = LocalReduceMotion.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("拍药盒") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is ScanState.Capture -> CameraStep(
                    target = s.target,
                    onCapture = { bmp ->
                        if (s.target == ScanTarget.NAME) vm.recognizeName(bmp)
                        else vm.recognizeExpiry(bmp)
                    },
                )

                is ScanState.Recognizing -> RecognizingStep(s.target, reduceMotion)

                is ScanState.NameResult -> NameStep(s, vm)

                is ScanState.ExpiryResult -> ExpiryStep(s, vm)

                is ScanState.Error -> ErrorStep(s, vm)

                ScanState.Saved -> SavedStep(vm, onDone)
            }
        }
    }
}

// ---------------------------------------------------------------- 拍照

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun CameraStep(target: ScanTarget, onCapture: (Bitmap) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA)

    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    LaunchedEffect(Unit) {
        if (cameraPermission.status !is PermissionStatus.Granted) {
            cameraPermission.launchPermissionRequest()
        }
    }

    val granted = cameraPermission.status is PermissionStatus.Granted
    val isName = target == ScanTarget.NAME

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Text(
            if (isName) "第 1 步 / 共 2 步 · 拍药品名称" else "第 2 步 / 共 2 步 · 拍有效期",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (isName) "把药盒上的【药品名称】对准取景框，尽量只拍名称那一行。"
            else "把药盒上的【有效期至】对准取景框，尽量拍清楚数字。",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))

        if (!granted) {
            Text(
                "需要相机权限才能识别。也可以返回，手动录入药品。",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(8.dp),
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { pv ->
                        // 关键：默认 SurfaceView 会做图层穿透盖住上方的 Compose 文字，
                        // 改用 TextureView(COMPATIBLE) 让预览老老实实待在自身区域内。
                        pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewView = pv
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            val provider = future.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(pv.surfaceProvider)
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                            )
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clipToBounds(),
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { previewView?.bitmap?.let(onCapture) },
            enabled = granted,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .focusRing(RoundedCornerShape(28.dp)),
        ) { Text(if (isName) "拍这一行（名称）" else "拍这一行（日期）") }
    }
}

@Composable
private fun RecognizingStep(target: ScanTarget, reduceMotion: Boolean) {
    // WCAG 2.2.2：超过 5 秒的自动动画必须能停。这里到 5 秒就把循环动画换成静态文字，
    // 用户不需要去设置里关动效。
    var longWait by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(5_000)
        longWait = true
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 减少动画 或 已等待超过 5 秒：不显示无限循环进度条，只给一句话
        if (!reduceMotion && !longWait) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
        Text(
            when {
                longWait -> "还在识别，请稍等…（可以随时返回）"
                target == ScanTarget.NAME -> "正在识别药品名称…"
                else -> "正在识别日期…"
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

// ------------------------------------------------- 第一步：确认药品名称

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NameStep(state: ScanState.NameResult, vm: ScanViewModel) {
    // 默认预填：优先词库最佳匹配，其次启发式猜测
    var chosen by remember {
        mutableStateOf(state.candidates.firstOrNull()?.value ?: state.heuristic)
    }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("第 1 步：确认药品名称", style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
            value = chosen,
            onValueChange = { chosen = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("药品名称（可手动修改）") },
            singleLine = true,
        )

        Text("① 词库自动核对（点一下选用）", style = MaterialTheme.typography.labelLarge)
        if (state.candidates.isEmpty()) {
            Text(
                "词库里没找到相近的药名。可以从下面识别出的文字里选，或者直接手动输入。",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = state.candidates.chunked(2)
                rows.forEach { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { c ->
                            FilterChip(
                                selected = chosen == c.value,
                                onClick = { chosen = c.value },
                                // 芯片默认高度偏小，提升到 48dp 以符合触摸目标建议
                                modifier = Modifier.heightIn(min = 48.dp),
                                label = {
                                    Text(
                                        "${c.value} · ${confidenceLabel(c.score)}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        Text("② 从识别出的文字里选", style = MaterialTheme.typography.labelLarge)
        if (state.lines.isEmpty()) {
            Text("（没识别到文字）", style = MaterialTheme.typography.bodyMedium)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.lines.forEach { line ->
                    val isSelected = chosen == line
                    Surface(
                        onClick = { chosen = line },
                        modifier = Modifier
                            .fillMaxWidth()
                            // 最小 48dp 触摸高度，并暴露"已选中"语义给 TalkBack
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics { this.selected = isSelected },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            line,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }

        Button(
            onClick = { vm.confirmName(chosen) },
            enabled = chosen.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .focusRing(RoundedCornerShape(24.dp)),
        ) { Text("用这个名称，去拍日期") }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = vm::retakeName) { Text("重拍名称") }
        }

        Spacer(Modifier.height(4.dp))
        Text("识别到的原文：", style = MaterialTheme.typography.labelMedium)
        Text(state.rawText.ifBlank { "（无）" }, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * 把相似度百分比换成三档文字。
 * 长者不需要理解"87%"，也不想被一个虚假的精确数字牵着走。
 */
private fun confidenceLabel(score: Float): String = when {
    score >= 0.85f -> "很可能是"
    score >= 0.65f -> "可能是"
    else -> "或许是"
}

// ------------------------------------------- 第二步：确认日期 + 开封信息

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryStep(state: ScanState.ExpiryResult, vm: ScanViewModel) {
    var expiry by remember { mutableStateOf(state.suggestedExpiry) }
    var note by remember { mutableStateOf("") }
    var dosageFormId by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf(false) }
    var openedAt by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var customDaysInput by remember { mutableStateOf("") }
    var focusDays by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showFormMenu by remember { mutableStateOf(false) }
    var showOpenedPicker by remember { mutableStateOf(false) }
    val daysFocus = remember { FocusRequester() }
    val fmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }
    val options = if (state.expiryCandidates.isNotEmpty()) state.expiryCandidates else state.dateOptions

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("第 2 步：确认有效期", style = MaterialTheme.typography.titleMedium)
        Text("药品名称：" + (vm.currentName() ?: ""), style = MaterialTheme.typography.bodyLarge)

        if (state.productionDate != null) {
            Text("识别到的生产日期：${state.productionDate.format(fmt)}")
        }
        if (state.shelfLifeMonths != null) {
            Text("识别到的保质期：${state.shelfLifeMonths} 个月")
        }

        Text("确认有效期", style = MaterialTheme.typography.labelLarge)
        Button(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
            Text(expiry?.format(fmt) ?: "点这里选有效期")
        }
        if (state.suggestedExpiry != null) {
            Text(state.expiryNote, style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                "无法识别。也可以从候选里选一个日期，或直接输入日期。",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Text("识别到的日期（点一下选用）", style = MaterialTheme.typography.labelLarge)
        if (options.isEmpty()) {
            Text("（没识别到日期）", style = MaterialTheme.typography.bodyMedium)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { opt ->
                    val isSelected = expiry == opt.date
                    Surface(
                        onClick = { expiry = opt.date },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics { this.selected = isSelected },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                opt.date.format(fmt),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(opt.source, style = MaterialTheme.typography.bodySmall)
                            if (opt.recommended) {
                                Text(
                                    "推荐",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- 开封信息：决定"开封后使用期限" ----
        Text("这盒药开封了吗？", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier
                .fillMaxWidth()
                // 整行一个开关目标：读屏只读一次，点文字也能切换
                .toggleable(value = opened, role = Role.Switch, onValueChange = { opened = it })
                .focusRing(RoundedCornerShape(12.dp))
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("开封后有些药会很快失效", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = opened, onCheckedChange = null)
        }
        if (opened) {
            OutlinedButton(
                onClick = { showOpenedPicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRing(RoundedCornerShape(20.dp)),
            ) { Text("开封日期：" + (openedAt?.format(fmt) ?: "请选择")) }

            // 只有「其他」需要自定义：填"开封后可用天数"
            if (dosageFormId == BudRules.DosageForm.OTHER.id) {
                val days = customDaysInput.toIntOrNull()
                OutlinedTextField(
                    value = customDaysInput,
                    onValueChange = { customDaysInput = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(daysFocus),
                    label = { Text("开封后可用天数（必填）") },
                    supportingText = { Text("药房写「开封后 14 天」就填 14；1–365 之间") },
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
                    Modifier.fillMaxWidth(),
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

        Text("剂型（决定开封后能用多久）", style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                onClick = { showFormMenu = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { stateDescription = if (showFormMenu) "已展开" else "已折叠" },
            ) {
                Text(dosageFormId?.let { BudRules.labelFor(it) } ?: "未选择（按包装有效期）")
            }
            DropdownMenu(expanded = showFormMenu, onDismissRequest = { showFormMenu = false }) {
                for (form in BudRules.selectable) {
                    DropdownMenuItem(
                        text = {
                            Text(form.label + if (form.days != null) "（开封后 ${form.days} 天）" else "")
                        },
                        onClick = {
                            dosageFormId = form.id
                            showFormMenu = false
                            if (form.id != BudRules.DosageForm.OTHER.id) {
                                // 切回有规则的剂型：清掉隐藏的自定义天数
                                customDaysInput = ""
                            } else {
                                // 选「其他」：没有默认天数，直接聚焦到天数输入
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

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("备注（批号 / 厂家，可选）") },
            singleLine = true,
        )

        Button(
            onClick = {
                val exp = expiry ?: return@Button
                val finalOpened = if (opened) openedAt else null
                val finalDays = if (opened && dosageFormId == BudRules.DosageForm.OTHER.id) {
                    customDaysInput.toIntOrNull()
                } else {
                    null
                }
                // 剂型为「其他」时没有默认天数，必须给一个有效天数
                if (opened && dosageFormId == BudRules.DosageForm.OTHER.id &&
                    (finalDays == null || finalDays !in 1..365)
                ) {
                    return@Button
                }
                vm.saveWithExpiry(
                    expiry = exp,
                    note = note,
                    dosageForm = dosageFormId,
                    openedAt = finalOpened,
                    customBudDays = finalDays,
                )
            },
            enabled = expiry != null,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) { Text("保存") }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = vm::retakeExpiry) { Text("重拍日期") }
            TextButton(onClick = vm::retakeName) { Text("重拍名称") }
        }

        Spacer(Modifier.height(4.dp))
        Text("识别到的原文：", style = MaterialTheme.typography.labelMedium)
        Text(state.rawText.ifBlank { "（无）" }, style = MaterialTheme.typography.bodySmall)
    }

    if (showPicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = expiry?.toEpochDay()?.times(86_400_000),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { ms ->
                        expiry = LocalDate.ofEpochDay(ms / 86_400_000)
                    }
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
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

// ---------------------------------------------------------------- 保存成功

@Composable
private fun SavedStep(vm: ScanViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val spoken = "已保存：" + (vm.currentName() ?: "药品")
    // 开着 TalkBack 时不再用 TTS：两路语音会互相打断
    val talkBackOn = remember {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }
    val tts = remember {
        if (talkBackOn) null else runCatching { TextToSpeech(context) { } }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }
    LaunchedEffect(Unit) {
        // 语音确认：对长者来说，比屏幕上闪一下"已保存"有效得多
        runCatching {
            tts?.language = Locale.SIMPLIFIED_CHINESE
            tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "saved")
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("已保存", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(spoken, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(32.dp))
        // 不再 1.2 秒后自动跳走：读屏用户还没听完就被带走，也不知道发生了什么
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) { Text("完成") }
    }
}

// ---------------------------------------------------------------- 出错

@Composable
private fun ErrorStep(state: ScanState.Error, vm: ScanViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("无法识别", style = MaterialTheme.typography.titleMedium)
        Text(
            state.msg + "。请重拍，或者返回后手动录入。",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = vm::retryCurrent,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) { Text("重拍") }
        TextButton(onClick = vm::retakeName) { Text("从第 1 步重来") }
    }
}
