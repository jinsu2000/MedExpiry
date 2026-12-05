package com.example.medexpiry.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * 药品实体：记录名称、有效期、批号/厂家、备注与创建时间。
 *
 * v2 起增加五个字段：
 *  - [dosageForm]  剂型，决定开封后可用天数（见 util/BudRules）；
 *  - [openedAt]    开封日期；为空表示未开封，只按包装有效期判断；
 *  - [managedBy]   由谁管理（self / caregiver），用于照顾者场景的清单导出；
 *  - [disposedAt]  处理（丢弃）日期；非空表示这盒药已经处理掉，不再提醒；
 *  - [snoozeUntil] 稍后提醒到此日（含）为止，用于"稍后再说"而不丢记录。
 *
 * 用"状态字段"而不是"直接删除"来表达处理结果，是为了两件事：
 * 一是通知上的动作可撤销；二是用户能回看"这个月丢掉了几盒过期药"。
 */
@Entity(tableName = "drugs")
data class Drug(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val expiryDate: LocalDate,
    val batchNo: String? = null,
    val manufacturer: String? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** 剂型 id，取值见 [com.example.medexpiry.util.BudRules] */
    val dosageForm: String? = null,
    /** 开封日期；null = 未开封 */
    val openedAt: LocalDate? = null,
    /** 管理者：null/self = 本人，caregiver = 家人代管 */
    val managedBy: String? = null,
    /** 已处理（丢弃）日期 */
    val disposedAt: LocalDate? = null,
    /** 稍后提醒：此日期（含）之前不再推送 */
    val snoozeUntil: LocalDate? = null,
    /**
     * 自定义的"开封后可用天数"。
     *
     * 「其他」剂型没有默认天数，由用户填一个数字（例如 14 天），停止使用日期 = 开封日 + 天数。
     * 用天数而不是日期，是因为用户知道的是"开盖后还能用多久"，而不是"哪天用完"；
     * 换了开封日期，停止日期也会跟着走，不会出现"改了开封日却忘了改停用日"。
     */
    val customBudDays: Int? = null,
    /**
     * v1.2.0/1.2.1 遗留的"自定义停用日期"。
     * 已不再由界面写入，仅用于兼容那两个版本的旧记录；新逻辑优先读 [customBudDays]。
     */
    val customBudDate: LocalDate? = null,
)
