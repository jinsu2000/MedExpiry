package com.example.medexpiry.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.medexpiry.data.model.Drug
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface DrugDao {

    @Query("SELECT * FROM drugs ORDER BY expiryDate ASC")
    fun observeAll(): Flow<List<Drug>>

    @Query("SELECT * FROM drugs WHERE name LIKE :q ORDER BY expiryDate ASC")
    fun searchByName(q: String): Flow<List<Drug>>

    @Query("SELECT * FROM drugs ORDER BY expiryDate ASC")
    suspend fun getAll(): List<Drug>

    /** 有效期落在 [from, to] 区间内的药品（用于临期/过期巡检） */
    @Query("SELECT * FROM drugs WHERE expiryDate BETWEEN :from AND :to ORDER BY expiryDate ASC")
    fun findExpiringBetween(from: LocalDate, to: LocalDate): Flow<List<Drug>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(drug: Drug): Long

    @Update
    suspend fun update(drug: Drug)

    @Delete
    suspend fun delete(drug: Drug)

    @Query("SELECT * FROM drugs WHERE id = :id")
    suspend fun getById(id: Long): Drug?

    /** 已录入过的药品名称（去重），用作药名识别的补充词库 */
    @Query("SELECT DISTINCT name FROM drugs WHERE name <> '' ORDER BY name ASC")
    suspend fun distinctNames(): List<String>
}
