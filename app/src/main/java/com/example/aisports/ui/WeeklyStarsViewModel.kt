package com.example.aisports.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.WeeklyStarsResponse
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WeeklyStarsUiState(
    val loading: Boolean = false,
    val response: WeeklyStarsResponse? = null,
    val selectedWeekStart: String? = null,
    val latestWeekStart: String? = null,
    val currentWeekStart: String = WeeklyStarWeeks.currentWeekStart(),
    val errorMessage: String? = null,
) {
    val canGoToNextWeek: Boolean
        get() = selectedWeekStart != null &&
            latestWeekStart != null &&
            selectedWeekStart < latestWeekStart

    val isShowingLatest: Boolean
        get() = selectedWeekStart != null && selectedWeekStart == latestWeekStart

    val isCurrentWeekInProgress: Boolean
        get() = isShowingLatest && latestWeekStart != currentWeekStart
}

class WeeklyStarsViewModel(
    private val schoolCode: String,
    private val classId: Long?,
    private val repository: MobileSportsRepository,
    currentWeekStart: String = WeeklyStarWeeks.currentWeekStart(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        WeeklyStarsUiState(
            loading = schoolCode.isNotBlank(),
            currentWeekStart = currentWeekStart,
        ),
    )
    val uiState: StateFlow<WeeklyStarsUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        loadWeek(null)
    }

    fun showPreviousWeek() {
        val current = _uiState.value.selectedWeekStart ?: return
        loadWeek(WeeklyStarWeeks.shiftDays(current, -7))
    }

    fun showNextWeek() {
        val state = _uiState.value
        if (!state.canGoToNextWeek) return
        val latest = state.latestWeekStart ?: return
        val current = state.selectedWeekStart ?: return
        val next = WeeklyStarWeeks.shiftDays(current, 7).coerceAtMost(latest)
        loadWeek(next)
    }

    fun refresh() {
        loadWeek(_uiState.value.selectedWeekStart)
    }

    private fun loadWeek(weekStart: String?) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (schoolCode.isBlank()) {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    response = null,
                    errorMessage = "请先配置学校编号",
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                loading = true,
                response = null,
                selectedWeekStart = weekStart ?: _uiState.value.selectedWeekStart,
                errorMessage = null,
            )
            runCatching {
                repository.getWeeklyStars(
                    schoolCode = schoolCode,
                    classId = classId,
                    weekStart = weekStart,
                )
            }.onSuccess { response ->
                val responseWeek = response.weekStart.ifBlank { weekStart.orEmpty() }
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    response = response,
                    selectedWeekStart = responseWeek,
                    latestWeekStart = _uiState.value.latestWeekStart
                        ?: responseWeek.takeIf { weekStart == null },
                    errorMessage = null,
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    response = null,
                    errorMessage = error.message ?: "每周运动之星加载失败",
                )
            }
        }
    }

    class Factory(
        private val schoolCode: String,
        private val classId: Long?,
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WeeklyStarsViewModel(
                schoolCode = schoolCode,
                classId = classId,
                repository = repository,
            ) as T
        }
    }
}

internal object WeeklyStarWeeks {
    private val timeZone: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun currentWeekStart(now: Date = Date()): String {
        val calendar = Calendar.getInstance(timeZone, Locale.CHINA).apply {
            time = now
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) + 5) % 7
            add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
        }
        return formatter().format(calendar.time)
    }

    fun shiftDays(date: String, days: Int): String {
        val parsed = runCatching { formatter().parse(date) }.getOrNull()
            ?: return date
        val calendar = Calendar.getInstance(timeZone, Locale.CHINA).apply {
            time = parsed
            add(Calendar.DAY_OF_MONTH, days)
        }
        return formatter().format(calendar.time)
    }

    private fun formatter() = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
        isLenient = false
        timeZone = WeeklyStarWeeks.timeZone
    }
}
