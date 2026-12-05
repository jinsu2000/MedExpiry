package com.example.medexpiry.reminder

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** 影响界面呈现的两项无障碍偏好 */
data class AccessibilityOptions(
    /** 减少动画：关掉过渡与循环动效（光敏性癫痫与认知负荷考虑） */
    val reduceMotion: Boolean = false,
    /** 高对比配色：低视力用户可读性优先 */
    val highContrast: Boolean = false,
)

/**
 * 设置项持久化：提醒相关 + 无障碍偏好 + 首次启动标记。
 *
 * 无障碍偏好额外用 [accessibility] 暴露成 StateFlow：
 * 设置页一改，主题立即跟着变，不用重启 App。
 */
object SettingsStore {

    private val LEAD_DAYS = intPreferencesKey("lead_days")
    private val OCR_ENGINE = stringPreferencesKey("ocr_engine")
    private val NOTIFY_HOUR = intPreferencesKey("notify_hour")
    private val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    private val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
    private val DISCLAIMER_SEEN = booleanPreferencesKey("disclaimer_seen")

    private val _accessibility = MutableStateFlow(AccessibilityOptions())
    val accessibility: StateFlow<AccessibilityOptions> = _accessibility

    suspend fun getLeadDays(ctx: Context): Int =
        ctx.dataStore.data.map { it[LEAD_DAYS] ?: 7 }.first()

    suspend fun setLeadDays(ctx: Context, value: Int) {
        ctx.dataStore.edit { it[LEAD_DAYS] = value }
    }

    suspend fun getOcrEngine(ctx: Context): String =
        ctx.dataStore.data.map { it[OCR_ENGINE] ?: "mlkit" }.first()

    suspend fun setOcrEngine(ctx: Context, value: String) {
        ctx.dataStore.edit { it[OCR_ENGINE] = value }
    }

    suspend fun getNotifyHour(ctx: Context): Int =
        ctx.dataStore.data.map { it[NOTIFY_HOUR] ?: 9 }.first()

    suspend fun setNotifyHour(ctx: Context, value: Int) {
        ctx.dataStore.edit { it[NOTIFY_HOUR] = value }
    }

    suspend fun getAccessibility(ctx: Context): AccessibilityOptions {
        val prefs = ctx.dataStore.data.first()
        val options = AccessibilityOptions(
            reduceMotion = prefs[REDUCE_MOTION] ?: false,
            highContrast = prefs[HIGH_CONTRAST] ?: false,
        )
        _accessibility.value = options
        return options
    }

    suspend fun setReduceMotion(ctx: Context, value: Boolean) {
        ctx.dataStore.edit { it[REDUCE_MOTION] = value }
        _accessibility.value = _accessibility.value.copy(reduceMotion = value)
    }

    suspend fun setHighContrast(ctx: Context, value: Boolean) {
        ctx.dataStore.edit { it[HIGH_CONTRAST] = value }
        _accessibility.value = _accessibility.value.copy(highContrast = value)
    }

    suspend fun isDisclaimerSeen(ctx: Context): Boolean =
        ctx.dataStore.data.map { it[DISCLAIMER_SEEN] ?: false }.first()

    suspend fun setDisclaimerSeen(ctx: Context) {
        ctx.dataStore.edit { it[DISCLAIMER_SEEN] = true }
    }
}
