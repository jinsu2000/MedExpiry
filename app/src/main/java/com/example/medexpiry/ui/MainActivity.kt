package com.example.medexpiry.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.platform.LocalContext
import com.example.medexpiry.MedExpiryApplication
import com.example.medexpiry.reminder.ReminderScheduler
import com.example.medexpiry.reminder.SettingsStore
import com.example.medexpiry.ui.viewmodel.DrugViewModel
import com.example.medexpiry.ui.viewmodel.ManualEntryViewModel
import com.example.medexpiry.ui.viewmodel.ScanViewModel

class MainActivity : ComponentActivity() {

    // Android 13+ 需要运行时申请通知权限，否则过期提醒不会显示
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** 通知点进来时要打开的药品 id（冷启动与热启动都走这里） */
    private var pendingDrugId by mutableStateOf(-1L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        pendingDrugId = intent?.getLongExtra(EXTRA_OPEN_DRUG_ID, -1L) ?: -1L
        val repo = (application as MedExpiryApplication).container.repository

        setContent {
            val context = LocalContext.current
            // 无障碍偏好在设置页改动后立即生效（SettingsStore 用 StateFlow 暴露）
            val a11y by SettingsStore.accessibility.collectAsState()
            LaunchedEffect(Unit) {
                // 首次从磁盘读入
                SettingsStore.getAccessibility(context)
            }
            // 设置里改了提醒时间就重排一次（幂等，重复调用安全）
            LaunchedEffect(Unit) {
                ReminderScheduler.scheduleDaily(context, SettingsStore.getNotifyHour(context))
            }

            MedExpiryTheme(
                highContrast = a11y.highContrast,
                // 系统里把"动画时长"设为 0（开发者选项/无障碍），就等同用户要求减少动画
                reduceMotion = a11y.reduceMotion || systemAnimationsDisabled(context),
            ) {
                val nav = rememberNavController()

                // 从通知进来：直接打开对应药品详情
                LaunchedEffect(pendingDrugId) {
                    val id = pendingDrugId
                    if (id > 0L) {
                        nav.navigate("detail/$id")
                        pendingDrugId = -1L
                    }
                }

                NavHost(nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            vm = remember { DrugViewModel(repo) },
                            onScan = { nav.navigate("scan") },
                            onDetail = { id -> nav.navigate("detail/$id") },
                            onSettings = { nav.navigate("settings") },
                            onManual = { nav.navigate("manual") },
                            onEducation = { nav.navigate("education") },
                        )
                    }
                    composable("scan") {
                        ScanScreen(
                            vm = remember { ScanViewModel(repo) },
                            onDone = { nav.popBackStack() },
                            onCancel = { nav.popBackStack() },
                        )
                    }
                    composable(
                        "detail/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { back ->
                        val id = back.arguments?.getLong("id") ?: 0L
                        DrugDetailScreen(
                            id = id,
                            repo = repo,
                            onBack = { nav.popBackStack() },
                            onEdit = { drugId -> nav.navigate("edit/$drugId") },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(onBack = { nav.popBackStack() })
                    }
                    composable("manual") {
                        ManualEntryScreen(
                            vm = remember { ManualEntryViewModel(repo) },
                            editingId = null,
                            onSaved = { nav.popBackStack() },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable(
                        "edit/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { back ->
                        val id = back.arguments?.getLong("id") ?: 0L
                        ManualEntryScreen(
                            vm = remember { ManualEntryViewModel(repo) },
                            editingId = id,
                            onSaved = { nav.popBackStack() },
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable("education") {
                        EducationScreen(onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getLongExtra(EXTRA_OPEN_DRUG_ID, -1L)
        if (id > 0L) pendingDrugId = id
    }

    /** 系统"动画时长"为 0 时视为用户要求减少动画（与自带的开关取或） */
    private fun systemAnimationsDisabled(context: android.content.Context): Boolean = runCatching {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }.getOrDefault(false)

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_DRUG_ID = "open_drug_id"
    }
}
