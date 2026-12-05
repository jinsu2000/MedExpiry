package com.example.medexpiry.data.repository

import com.example.medexpiry.data.db.AppDatabase
import com.example.medexpiry.data.model.Drug
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class DrugRepository(private val db: AppDatabase) {

    /** 全部药品（按有效期升序） */
    fun observeAll(): Flow<List<Drug>> = db.drugDao().observeAll()

    /** 按药品名称模糊搜索；空白时返回全部 */
    fun searchByName(query: String): Flow<List<Drug>> =
        if (query.isBlank()) db.drugDao().observeAll()
        else db.drugDao().searchByName("%${query.trim()}%")

    suspend fun getAll(): List<Drug> = db.drugDao().getAll()

    fun findExpiringBetween(from: LocalDate, to: LocalDate): Flow<List<Drug>> =
        db.drugDao().findExpiringBetween(from, to)

    suspend fun insert(drug: Drug): Long = db.drugDao().insert(drug)

    suspend fun update(drug: Drug) = db.drugDao().update(drug)

    suspend fun delete(drug: Drug) = db.drugDao().delete(drug)

    suspend fun getById(id: Long): Drug? = db.drugDao().getById(id)

    /** 历史药名（供药品名自动核对作为补充词库） */
    suspend fun distinctNames(): List<String> = db.drugDao().distinctNames()
}
