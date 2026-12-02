package com.obak.ai.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object VoiceToggle {

    var counter by mutableStateOf(0)
        private set

    /** নিচের মাইক বোতাম চাপলে এটি কল হয়। */
    fun request() {
        counter++
    }
}