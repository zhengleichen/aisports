package com.example.aisports.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.aisports.data.LeaderboardResponse
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.model.LeaderboardMetric
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.LeaderboardScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LeaderboardUiState(
    val period: LeaderboardPeriod = LeaderboardPeriod.WEEK,
    val metric: LeaderboardMetric = LeaderboardMetric.TOTAL,
    val scope: LeaderboardScope = LeaderboardScope.SCHOOL,
    val loading: Boolean = false,
    val response: LeaderboardResponse? = null,
    val errorMessage: String? = null,
)

class LeaderboardViewModel(
    private val sportCode: String,
    private val schoolCode: String,
    private val classId: Long?,
    private val repository: MobileSportsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        LeaderboardUiState(
            scope = if (classId != null) LeaderboardScope.CLASS else LeaderboardScope.SCHOOL,
            loading = schoolCode.isNotBlank(),
        ),
    )
    val uiState: StateFlow<LeaderboardUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun selectPeriod(period: LeaderboardPeriod) {
        if (_uiState.value.period == period) return
        _uiState.value = _uiState.value.copy(period = period)
        refresh()
    }

    fun selectMetric(metric: LeaderboardMetric) {
        if (_uiState.value.metric == metric) return
        _uiState.value = _uiState.value.copy(metric = metric)
        refresh()
    }

    fun selectScope(scope: LeaderboardScope) {
        if (_uiState.value.scope == scope) return
        _uiState.value = _uiState.value.copy(scope = scope)
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val filters = _uiState.value
            if (schoolCode.isBlank()) {
                _uiState.value = filters.copy(
                    loading = false,
                    response = null,
                    errorMessage = "请先配置学校编号",
                )
                return@launch
            }
            if (filters.scope == LeaderboardScope.CLASS && classId == null) {
                _uiState.value = filters.copy(
                    loading = false,
                    response = null,
                    errorMessage = "请先选择学生绑定班级",
                )
                return@launch
            }
            _uiState.value = filters.copy(loading = true, errorMessage = null)
            runCatching {
                repository.getLeaderboard(
                    sportCode = sportCode,
                    period = filters.period,
                    metric = filters.metric,
                    scope = filters.scope,
                    schoolCode = schoolCode,
                    classId = if (filters.scope == LeaderboardScope.CLASS) classId else null,
                )
            }.onSuccess { response ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    response = response,
                    errorMessage = null,
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    response = null,
                    errorMessage = error.message ?: "排行榜加载失败",
                )
            }
        }
    }

    class Factory(
        private val sportCode: String,
        private val schoolCode: String,
        private val classId: Long?,
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LeaderboardViewModel(sportCode, schoolCode, classId, repository) as T
        }
    }
}
