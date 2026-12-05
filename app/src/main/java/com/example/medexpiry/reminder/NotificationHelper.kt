package com.example.medexpiry.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.medexpiry.ui.MainActivity

/**
 * 通知渠道与发送封装。
 *
 * 两条原则（改这里之前先读）：
 * 1. **锁屏不显示药名**：药品属于敏感健康资料，锁屏上会被家人、室友、同事看到。
 *    所以主通知用 VISIBILITY_PRIVATE，另配一条不含药名的 publicVersion。
 * 2. **一次巡检只发一条**：过去每个药各发一条，8 盒过期药就是 8 条通知，
 *    结果是用户直接关掉通知——通知关了，这个产品就不存在了。
 */
object NotificationHelper {

    const val CHANNEL_ID = "med_expiry_alert_v2"
    private const val LEGACY_CHANNEL_ID = "med_expiry_channel"
    private const val CHANNEL_NAME = "药品过期提醒（重要）"

    /** 汇总通知只用这一个 id，重复发送会覆盖而不是堆叠 */
    const val NOTIFICATION_ID = 2001

    private const val REQ_OPEN = 1
    private const val REQ_DISPOSE = 2
    private const val REQ_SNOOZE = 3

    fun ensureChannel(context: Context) {
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // 删除旧的低优先级渠道，避免同一条提醒走旧渠道而不弹出
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_ID) }

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "药品临期与过期提醒，会以横幅 + 声音提示，一次只发一条汇总"
            enableLights(true)
            lightColor = 0xFFD32F2F.toInt()
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300)
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            setSound(
                Settings.System.DEFAULT_NOTIFICATION_URI,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * 发送一条汇总提醒。
     *
     * @param expiredCount 已过期数量
     * @param soonCount    临期数量
     * @param lines        逐条说明，最多显示 5 条
     * @param targetDrugId 用户点开/执行动作时作用的药品（通常是最近到期的那一盒）
     */
    fun notifySummary(
        context: Context,
        expiredCount: Int,
        soonCount: Int,
        lines: List<String>,
        targetDrugId: Long,
    ) {
        ensureChannel(context)

        val title = buildString {
            if (expiredCount > 0) append("$expiredCount 盒已过期")
            if (expiredCount > 0 && soonCount > 0) append("、")
            if (soonCount > 0) append("$soonCount 盒临期")
        }.ifBlank { "有药品需要处理" }

        val text = lines.take(2).joinToString("；").ifBlank { "点按查看详情" }
        val bigText = lines.take(5).joinToString("\n") + if (lines.size > 5) "\n…" else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // 锁屏只看到"有提醒"，看不到药名
            .setPublicVersion(publicVersion(context))
            .setColor(0xFFD32F2F.toInt())
            .setColorized(true)
            .setContentIntent(openIntent(context, targetDrugId))
            .addAction(0, "已丢弃", actionIntent(context, targetDrugId, NotificationActionReceiver.ACTION_DISPOSE, REQ_DISPOSE))
            .addAction(0, "3 天后再提醒", actionIntent(context, targetDrugId, NotificationActionReceiver.ACTION_SNOOZE, REQ_SNOOZE))
            .setAutoCancel(true)
            // 同一条汇总不重复打扰：内容变了才提醒
            .setOnlyAlertOnce(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    /** 撤销汇总通知（没有需要提醒的药品时调用） */
    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    /** 锁屏版本：不含任何药名或数量 */    private fun publicVersion(context: Context): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("有 1 条药品提醒")
            .setContentText("点按查看")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

    private fun openIntent(context: Context, drugId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_DRUG_ID, drugId)
        }
        return PendingIntent.getActivity(
            context, REQ_OPEN, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(
        context: Context,
        drugId: Long,
        action: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_DRUG_ID, drugId)
        }
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
