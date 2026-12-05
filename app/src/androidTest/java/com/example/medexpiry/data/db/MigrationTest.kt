package com.example.medexpiry.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库迁移测试（跑在模拟器/真机上）。
 *
 * 为什么需要它：v1→v4 有三次迁移，且都是 `ALTER TABLE ADD COLUMN`。
 * 只靠"编译通过"无法保证迁移后列名、类型、可空性与实体一致——那会在真实用户升级时抛
 * IllegalStateException。这里用 Room 官方的 MigrationTestHelper，拿导出的 2.json 建一个 v2 库，
 * 跑 2→3→4，再让 Room 校验最终 schema。
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate2To4_keepsRows_andAddsNewColumns() {
        // 1) 造一个 v2 库，并插入一条"旧版本"记录
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL(
                "INSERT INTO drugs (name, expiryDate, createdAt) VALUES ('旧记录', '2027-01-31', 1)"
            )
            close()
        }

        // 2) 跑 2→3→4；validateDroppedTables=true 会让 Room 校验最终 schema 与实体一致
        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
        )

        // 3) 旧数据还在，新列存在且为空
        db.query("SELECT name, customBudDays FROM drugs").use { cursor ->
            assertTrue("迁移后旧记录应仍然存在", cursor.moveToFirst())
            assertEquals("旧记录", cursor.getString(0))
            assertTrue("customBudDays 应为空", cursor.isNull(1))
        }
        db.close()
    }

    @Test
    fun migrate3To4_canStoreCustomDays() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL("INSERT INTO drugs (name, expiryDate, createdAt) VALUES ('a', '2027-01-31', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            AppDatabase.MIGRATION_3_4,
        )
        db.execSQL("UPDATE drugs SET customBudDays = 14 WHERE name = 'a'")
        db.query("SELECT customBudDays FROM drugs WHERE name = 'a'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(14, cursor.getInt(0))
        }
        db.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
