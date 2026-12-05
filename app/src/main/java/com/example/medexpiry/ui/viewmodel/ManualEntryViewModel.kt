package com.example.medexpiry.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medexpiry.MedExpiryApplication
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 手动录入 / 编辑：填写名称、有效期、（可选）剂型与开封日期、批号、厂家、备注。
 *
 * 同一个界面承担"新增"与"编辑"两种情况：传 [editingId] 即进入编辑。
 */
class ManualEntryViewModel(private val repo: DrugRepository) : ViewModel() {

    suspend fun load(id: Long): Drug? = repo.getById(id)

    fun save(
        editingId: Long?,
        name: String,
        expiry: LocalDate,
        dosageForm: String?,
        openedAt: LocalDate?,
        customBudDays: Int?,
        batchNo: String?,
        manufacturer: String?,
        note: String?,
        onSaved: () -> Unit = {},
    ) {
        viewModelScope.launch {
            if (editingId != null) {
                val existing = repo.getById(editingId)
                if (existing != null) {
                    repo.update(
                        existing.copy(
                            name = name,
                            expiryDate = expiry,
                            dosageForm = dosageForm,
                            openedAt = openedAt,
                            customBudDays = customBudDays,
                            // 旧的"固定日期"字段不再使用，保存时一并清掉
                            customBudDate = null,
                            batchNo = batchNo,
                            manufacturer = manufacturer,
                            note = note,
                        )
                    )
                }
            } else {
                repo.insert(
                    Drug(
                        name = name,
                        expiryDate = expiry,
                        dosageForm = dosageForm,
                        openedAt = openedAt,
                        customBudDays = customBudDays,
                        batchNo = batchNo,
                        manufacturer = manufacturer,
                        note = note,
                    )
                )
            }
            // 新增/修改后立刻跑一次巡检，让"刚录进去就已经过期"的情况马上被看到
            runCatching {
                com.example.medexpiry.reminder.ReminderScheduler.runNow(MedExpiryApplication.instance)
            }
            onSaved()
        }
    }
}
