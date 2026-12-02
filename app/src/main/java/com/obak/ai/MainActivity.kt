package com.obak.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.obak.ai.auth.GoogleAuth
import com.obak.ai.ui.intro.IntroScreen
import com.obak.ai.ui.intro.IntroStore
import com.obak.ai.ui.navigation.ObakApp
import com.obak.ai.ui.onboarding.OnboardingScreen
import com.obak.ai.ui.theme.ObakTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ObakTheme {
                val context = LocalContext.current
                var introDone by remember { mutableStateOf(IntroStore.isShown(context)) }
                var signedIn by remember { mutableStateOf(GoogleAuth.isSignedIn(context)) }
                if (!introDone) {
                    IntroScreen(onFinished = {
                        IntroStore.markShown(context)
                        introDone = true
                    })
                } else if (!signedIn) {
                    OnboardingScreen(onSignedIn = { signedIn = true })
                } else {
                    ObakApp()
                }
            }
        }
    }
}
