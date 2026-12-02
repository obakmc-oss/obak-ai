package com.obak.ai.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.obak.ai.R

enum class ObakScreen(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    HOME("home", R.string.nav_home, Icons.Filled.Home),
    CHAT("chat", R.string.nav_chat, Icons.AutoMirrored.Filled.Chat),
    MIC("voice", R.string.nav_mic, Icons.Filled.Mic),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings),
    UPDATES("updates", R.string.nav_updates, Icons.Filled.Notifications);

    companion object {
        /** Never returns null: unknown or missing routes fall back to HOME. */
        fun fromRoute(route: String?): ObakScreen =
            values().firstOrNull { it.route == route } ?: HOME
    }
}