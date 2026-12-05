package com.example.medexpiry.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.medexpiry.MedExpiryApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 处理通知上的两个动作：
 *  - 已丢弃：把这条记录标记为已处理（不删除，用户还能回看）；
 *  - 稍后提醒：3 天内不再推送这一条。
 *
 * 为什么用广播而不是在 Activity 里处理：通知动作要能在 App 未打开时生效。
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val drugId = intent.getLongExtra(EXTRA_DRUG_ID, -1L)
        if (drugId <= 0L) return
        val action = intent.action ?: return
        val app = context.applicationContext as? MedExpiryApplication ?: return
        val repo = app.container.repository

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val drug = repo.getById(drugId)
                if (drug != null) {
                    when (action) {
                        ACTION_DISPOSE -> repo.update(drug.copy(disposedAt = LocalDate.now()))
                        ACTION_SNOOZE -> repo.update(
                            drug.copy(snoozeUntil = LocalDate.now().plusDays(SNOOZE_DAYS)),
                        )
                    }
                }
                NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DISPOSE = "com.example.medexpiry.action.DISPOSE"
        const val ACTION_SNOOZE = "com.example.medexpiry.action.SNOOZE"
        const val EXTRA_DRUG_ID = "drug_id"
        const val SNOOZE_DAYS = 3L
    }
}
