package com.obak.ai.presentation.home

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import com.obak.ai.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HomeUiState(
    @StringRes val greetingRes: Int = R.string.greeting_day,
    val timeText: String = ""
)

class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private fun buildState(): HomeUiState {
        val now = LocalTime.now()
        val greeting = when (now.hour) {
            in 5..11 -> R.string.greeting_morning
            in 12..16 -> R.string.greeting_day
            else -> R.string.greeting_evening
        }
        return HomeUiState(
            greetingRes = greeting,
            timeText = now.format(DateTimeFormatter.ofPattern("HH:mm"))
        )
    }
}