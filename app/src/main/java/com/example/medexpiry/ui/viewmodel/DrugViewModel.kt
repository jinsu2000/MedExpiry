package com.example.medexpiry.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medexpiry.data.model.Drug
import com.example.medexpiry.data.repository.DrugRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 首页：药品名称搜索 + 列表。
 */
class DrugViewModel(private val repo: DrugRepository) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    val drugs: StateFlow<List<Drug>> = _query
        .flatMapLatest { q -> repo.searchByName(q) }
        .stateIn(
            scope = viewModelScope,
            started = kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    fun setQuery(q: String) {
        _query.value = q
    }
}
