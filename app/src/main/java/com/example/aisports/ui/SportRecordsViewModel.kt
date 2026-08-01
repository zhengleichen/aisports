package com.example.aisports.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SportRecordDetailDto
import com.example.aisports.data.SportRecordListItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SportRecordsUiState(
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val items: List<SportRecordListItemDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val selectedSportCode: String? = null,
    val errorMessage: String? = null,
) {
    val hasMore: Boolean
        get() = items.size < total
}

class SportRecordsViewModel(
    private val studentNo: String,
    initialSportCode: String?,
    private val repository: MobileSportsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SportRecordsUiState(
            loading = studentNo.isNotBlank(),
            selectedSportCode = initialSportCode?.takeIf { it.isNotBlank() },
            errorMessage = if (studentNo.isBlank()) "请先选择学生" else null,
        ),
    )
    val uiState: StateFlow<SportRecordsUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        if (studentNo.isNotBlank()) load(reset = true)
    }

    fun selectSport(sportCode: String?) {
        val normalized = sportCode?.takeIf { it.isNotBlank() }
        if (_uiState.value.selectedSportCode == normalized) return
        _uiState.value = _uiState.value.copy(selectedSportCode = normalized)
        load(reset = true)
    }

    fun refresh() {
        load(reset = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.loadingMore || !state.hasMore) return
        load(reset = false)
    }

    private fun load(reset: Boolean) {
        if (studentNo.isBlank()) {
            _uiState.value = _uiState.value.copy(
                loading = false,
                loadingMore = false,
                items = emptyList(),
                total = 0,
                errorMessage = "请先选择学生",
            )
            return
        }
        if (!reset && loadJob?.isActive == true) return
        if (reset) loadJob?.cancel()

        val selectedSportCode = _uiState.value.selectedSportCode
        val requestedPage = if (reset) 1 else _uiState.value.page + 1
        _uiState.value = _uiState.value.copy(
            loading = reset,
            loadingMore = !reset,
            items = if (reset) emptyList() else _uiState.value.items,
            total = if (reset) 0 else _uiState.value.total,
            errorMessage = null,
        )
        loadJob = viewModelScope.launch {
            try {
                val response = repository.getSportRecords(
                    studentNo = studentNo,
                    sportCode = selectedSportCode,
                    page = requestedPage,
                    pageSize = PAGE_SIZE,
                )
                if (_uiState.value.selectedSportCode != selectedSportCode) return@launch
                val previousItems = if (reset) emptyList() else _uiState.value.items
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    loadingMore = false,
                    items = previousItems + response.items,
                    total = response.total,
                    page = response.page,
                    errorMessage = null,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (_uiState.value.selectedSportCode != selectedSportCode) return@launch
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    loadingMore = false,
                    errorMessage = error.message ?: "运动记录加载失败",
                )
            }
        }
    }

    class Factory(
        private val studentNo: String,
        private val initialSportCode: String?,
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SportRecordsViewModel(
                studentNo = studentNo,
                initialSportCode = initialSportCode,
                repository = repository,
            ) as T
        }
    }

    private companion object {
        const val PAGE_SIZE = 10
    }
}

data class SportRecordDetailUiState(
    val loading: Boolean = false,
    val record: SportRecordDetailDto? = null,
    val errorMessage: String? = null,
)

class SportRecordDetailViewModel(
    private val recordId: Long,
    private val studentNo: String,
    private val repository: MobileSportsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        SportRecordDetailUiState(
            loading = studentNo.isNotBlank(),
            errorMessage = if (studentNo.isBlank()) "请先选择学生" else null,
        ),
    )
    val uiState: StateFlow<SportRecordDetailUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        if (studentNo.isNotBlank()) refresh()
    }

    fun refresh() {
        if (studentNo.isBlank()) {
            _uiState.value = SportRecordDetailUiState(errorMessage = "请先选择学生")
            return
        }
        loadJob?.cancel()
        _uiState.value = _uiState.value.copy(loading = true, errorMessage = null)
        loadJob = viewModelScope.launch {
            try {
                val record = repository.getSportRecordDetail(recordId, studentNo)
                _uiState.value = SportRecordDetailUiState(record = record)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.value = SportRecordDetailUiState(
                    errorMessage = error.message ?: "运动记录详情加载失败",
                )
            }
        }
    }

    class Factory(
        private val recordId: Long,
        private val studentNo: String,
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SportRecordDetailViewModel(
                recordId = recordId,
                studentNo = studentNo,
                repository = repository,
            ) as T
        }
    }
}
