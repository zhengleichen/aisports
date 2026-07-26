package com.example.aisports.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.aisports.data.LeaderboardItemDto
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.model.LeaderboardPeriod
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LeaderboardUiState(
    val period: LeaderboardPeriod = LeaderboardPeriod.TOTAL,
    val durationSeconds: Int? = null,
    val loading: Boolean = true,
    val items: List<LeaderboardItemDto> = emptyList(),
    val errorMessage: String? = null,
)

class LeaderboardViewModel(
    private val sportCode: String,
    private val repository: MobileSportsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LeaderboardUiState())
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

    fun selectDuration(durationSeconds: Int?) {
        if (_uiState.value.durationSeconds == durationSeconds) return
        _uiState.value = _uiState.value.copy(durationSeconds = durationSeconds)
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val filters = _uiState.value
            _uiState.value = filters.copy(loading = true, errorMessage = null)
            runCatching {
                repository.getLeaderboard(
                    sportCode = sportCode,
                    period = filters.period,
                    durationSeconds = filters.durationSeconds,
                )
            }.onSuccess { items ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    items = items,
                    errorMessage = null,
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    items = emptyList(),
                    errorMessage = error.message ?: "排行榜加载失败",
                )
            }
        }
    }

    class Factory(
        private val sportCode: String,
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LeaderboardViewModel(sportCode, repository) as T
        }
    }
}
