package com.example.medexpiry

import android.app.Application
import androidx.room.Room
import com.example.medexpiry.data.db.AppDatabase
import com.example.medexpiry.data.repository.DrugRepository
import com.example.medexpiry.ocr.OcrEngineProvider
import com.example.medexpiry.reminder.ReminderScheduler
import com.example.medexpiry.reminder.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MedExpiryApplication : Application() {

    lateinit var container: AppContainer
        private set

    companion object {
        /** 供 OcrEngine 等无 Context 的组件获取应用上下文 */
        lateinit var instance: MedExpiryApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)

        // 按上次设置恢复 OCR 引擎
        CoroutineScope(Dispatchers.IO).launch {
            OcrEngineProvider.select(SettingsStore.getOcrEngine(this@MedExpiryApplication))
        }

        // 注册每日过期巡检
        ReminderScheduler.scheduleDaily(this)
    }
}

/** 轻量依赖容器（未引入 Hilt，保持骨架简单可编译） */
class AppContainer(context: Application) {
    private val database: AppDatabase = Room
        .databaseBuilder(context, AppDatabase::class.java, "med_expiry.db")
        // 显式迁移：不用 fallbackToDestructiveMigration，避免升级版本时清空用户的药单
        .addMigrations(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
        )
        .build()

    val repository: DrugRepository = DrugRepository(database)
}
