package com.example.medexpiry.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.medexpiry.MedExpiryApplication
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.util.ExpiryChecker
import com.example.medexpiry.util.ExpiryStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 每日巡检：找出已过期 / 临期的药品，**合并成一条**通知。
 *
 * 与旧实现的三处差别：
 * 1. 一条汇总，不再每药一条；
 * 2. 已处理（disposedAt 非空）与"稍后提醒"期内的不再推送；
 * 3. 判定用 ExpiryChecker.evaluate——同时考虑包装有效期与开封后期限。
 */
class ReminderWorker(
    private val context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as MedExpiryApplication).container.repository
        val leadDays = SettingsStore.getLeadDays(applicationContext).toLong()
        val today = LocalDate.now()
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")

        val actionable = repo.getAll().filter { drug ->
            drug.disposedAt == null && !isSnoozed(drug, today)
        }

        var expired = 0
        var soon = 0
        val lines = mutableListOf<String>()
        var earliest: Drug? = null
        var earliestDate: LocalDate? = null

        for (drug in actionable) {
            val info = ExpiryChecker.evaluate(
                packagingExpiry = drug.expiryDate,
                openedAt = drug.openedAt,
                dosageFormId = drug.dosageForm,
                customBudDate = drug.customBudDate,
                customBudDays = drug.customBudDays,
                today = today,
                leadDays = leadDays,
            )
            when (info.status) {
                ExpiryStatus.EXPIRED -> {
                    expired++
                    lines.add("${drug.name}：${info.effectiveExpiry.format(fmt)} 已过期")
                }
                ExpiryStatus.SOON -> {
                    soon++
                    lines.add("${drug.name}：还剩 ${info.daysLeft} 天（${info.effectiveExpiry.format(fmt)}）")
                }
                ExpiryStatus.OK -> continue
            }
            val current = earliestDate
            if (current == null || info.effectiveExpiry.isBefore(current)) {
                earliestDate = info.effectiveExpiry
                earliest = drug
            }
        }

        if (expired + soon == 0) {
            // 没有要提醒的：把可能残留的旧通知撤掉，避免"没药了还挂着红点"
            NotificationHelper.cancel(applicationContext)
            return Result.success()
        }

        NotificationHelper.notifySummary(
            context = applicationContext,
            expiredCount = expired,
            soonCount = soon,
            lines = lines,
            targetDrugId = earliest?.id ?: 0L,
        )
        return Result.success()
    }

    private fun isSnoozed(drug: Drug, today: LocalDate): Boolean {
        val until = drug.snoozeUntil ?: return false
        return !until.isBefore(today)
    }
}
