package com.example.medexpiry.reminder

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * 提醒调度：每日一次周期任务 + 手动立即触发。
 *
 * 时间点固定在用户设定的"提醒时刻"（默认 09:00），而不是让系统随便挑一个时间——
 * 过去没有初始延迟，巡检可能落在凌晨三点，通知自然被当成骚扰。
 */
object ReminderScheduler {

    private const val DAILY_WORK = "med_expiry_daily"

    /** 注册每日巡检（重复调度幂等） */
    fun scheduleDaily(context: Context, hour: Int = 9) {
        val initialDelay = delayUntilNext(hour)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelay.toMinutes().coerceAtLeast(1), TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /** 新增/修改药品后，立即跑一次检查（可选） */
    fun runNow(context: Context) {
        val request: WorkRequest =
            OneTimeWorkRequestBuilder<ReminderWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }

    /** 距离下一个 hour:00 还有多久 */
    internal fun delayUntilNext(hour: Int, now: LocalDateTime = LocalDateTime.now()): Duration {
        val target = now.toLocalDate().atTime(LocalTime.of(hour.coerceIn(0, 23), 0))
        val next = if (target.isAfter(now)) target else target.plusDays(1)
        return Duration.between(now, next)
    }
}
