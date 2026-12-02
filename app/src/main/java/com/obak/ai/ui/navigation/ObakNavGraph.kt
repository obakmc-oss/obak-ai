package com.obak.ai.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.obak.ai.presentation.chat.ChatViewModel
import com.obak.ai.ui.screens.ChatScreen
import com.obak.ai.ui.screens.CodingScreen
import com.obak.ai.ui.screens.HomeScreen
import com.obak.ai.ui.screens.PrivacyScreen
import com.obak.ai.ui.screens.SettingsScreen
import com.obak.ai.ui.screens.UpdatesScreen
import com.obak.ai.ui.screens.VoiceScreen

private const val PRIVACY_ROUTE = "privacy"
private const val CODING_ROUTE = "coding"

@Composable
fun ObakNavGraph(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = ObakScreen.HOME.route,
        modifier = modifier
    ) {
        composable(ObakScreen.HOME.route) { HomeScreen() }

        composable(ObakScreen.CHAT.route) {
            val chatViewModel: ChatViewModel = viewModel()
            ChatScreen(viewModel = chatViewModel)
        }

        composable(ObakScreen.MIC.route) { VoiceScreen() }

        composable(ObakScreen.SETTINGS.route) {
            val chatViewModel: ChatViewModel = viewModel()
            SettingsScreen(
                chatViewModel = chatViewModel,
                onOpenPrivacy = { navController.navigate(PRIVACY_ROUTE) },
                onOpenCoding = { navController.navigate(CODING_ROUTE) }
            )
        }

        composable(PRIVACY_ROUTE) {
            PrivacyScreen(onBack = { navController.popBackStack() })
        }

        composable(CODING_ROUTE) {
            CodingScreen()
        }

        composable(ObakScreen.UPDATES.route) { UpdatesScreen() }
    }
}