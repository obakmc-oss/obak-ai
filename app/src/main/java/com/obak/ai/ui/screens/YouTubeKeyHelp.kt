package com.obak.ai.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp

private const val YT_CONSOLE_URL = "https://console.cloud.google.com"

private const val YT_STEPS =
    "ধাপ ১: console.cloud.google.com খুলুন। আপনার Gmail দিয়ে ঢুকুন।\n\n" +
    "ধাপ ২: উপরে project-এর নামের জায়গায় চাপুন, তারপর New Project বেছে নতুন একটা project বানান। নাম যেকোনো হতে পারে।\n\n" +
    "ধাপ ৩: উপরের সার্চ ঘরে লিখুন YouTube Data API v3, ফলাফল থেকে সেটায় চাপুন, তারপর Enable চাপুন।\n\n" +
    "ধাপ ৪: বাঁ দিকের মেনু থেকে Credentials খুঁজুন। + Create credentials চাপুন, তারপর API key বাছুন। একটা লম্বা কোড আসবে, সেটা কপি করুন।\n\n" +
    "ধাপ ৫: এই অ্যাপের Settings-এ YouTube API Key ঘরে কপি করা কোডটা পেস্ট করুন, তারপর Save YouTube Key চাপুন।\n\n" +
    "সতর্কতা: এই key কারও সাথে শেয়ার করবেন না।"

@Composable
fun YouTubeKeyHelpDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "YouTube Key কীভাবে বানাবেন", fontSize = 18.sp)
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(text = YT_STEPS, fontSize = 14.sp)
            }
        },
        confirmButton = {
            Button(onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(YT_CONSOLE_URL))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }) {
                Text(text = "Google Cloud খুলুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "বন্ধ করুন")
            }
        }
    )
}