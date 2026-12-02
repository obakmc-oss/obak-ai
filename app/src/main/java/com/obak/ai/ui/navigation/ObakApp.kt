package com.obak.ai.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.getValue
private val AppDark = Color(0xFF05090F)

@Composable
fun ObakApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = ObakScreen.fromRoute(backStackEntry?.destination?.route)

    Scaffold(
        containerColor = AppDark,
        bottomBar = {
            ObakBottomBar(
                current = current,
                onSelect = { target ->
                    if (target == ObakScreen.MIC) {
                        navController.navigate(ObakScreen.HOME.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                        VoiceToggle.request()
                    } else {
                        navController.navigate(target.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        ObakNavGraph(
            navController = navController,
            modifier = Modifier.padding(innerPadding)
        )
    }
}