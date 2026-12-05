package com.example.medexpiry.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.medexpiry.data.model.Drug

/**
 * 数据库迁移历史：
 *  - 1 → 2：为「开封后使用期限」与「照顾者代办」增加五个字段；
 *  - 2 → 3：增加「自定义开封停用日期」（`customBudDate`）；
 *  - 3 → 4：增加「自定义开封后可用天数」（`customBudDays`）。用户知道的是"还能用几天"，
 *           而不是"哪天用完"，用天数可以让停止日期随开封日期自动变化。
 *
 * 注意：这里**不使用** fallbackToDestructiveMigration()。旧版本用过它，一旦 schema 变化就会清空用户数据——
 * 对"药单"这种只有用户自己才有的数据是不可接受的。
 */
@Database(entities = [Drug::class], version = 4, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun drugDao(): DrugDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drugs ADD COLUMN dosageForm TEXT")
                db.execSQL("ALTER TABLE drugs ADD COLUMN openedAt TEXT")
                db.execSQL("ALTER TABLE drugs ADD COLUMN managedBy TEXT")
                db.execSQL("ALTER TABLE drugs ADD COLUMN disposedAt TEXT")
                db.execSQL("ALTER TABLE drugs ADD COLUMN snoozeUntil TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drugs ADD COLUMN customBudDate TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drugs ADD COLUMN customBudDays INTEGER")
            }
        }
    }
}
