package com.obak.ai.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.obak.ai.device.ObakScreenReader
import com.obak.ai.device.ScreenCaptureActivity
import com.obak.ai.device.ScreenCaptureService

/** OBAK স্ক্রিন সেবা (লেখা পড়া) চালু আছে কিনা। */
fun isScreenReaderOn(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false

    val name = context.packageName + "/" + ObakScreenReader::class.java.name
    return enabled.split(":").any { it.equals(name, ignoreCase = true) }
}

@Composable
fun ScreenPermissionCard() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var readerOn by remember { mutableStateOf(isScreenReaderOn(context)) }
    var imageOn by remember { mutableStateOf(ScreenCaptureService.running) }
    var testText by remember { mutableStateOf("") }

    // অনুমতির পাতা থেকে ফিরলে অবস্থা নতুন করে দেখে
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readerOn = isScreenReaderOn(context)
                imageOn = ScreenCaptureService.running
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "স্ক্রিন দেখার অনুমতি",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = "১. স্ক্রিনের লেখা পড়া: " + if (readerOn) "চালু আছে" else "বন্ধ",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "সেটিংসে 'OBAK স্ক্রিন' চালু করুন। কল চলার সময় এটা চালু হয় না।",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("লেখা পড়ার অনুমতির পাতা খুলুন")
            }

            Text(
                text = "২. স্ক্রিনের ছবি দেখা: " + if (imageOn) "চালু আছে" else "বন্ধ",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "অনুমতি দেওয়ার সময় 'Start now' চাপুন। OBAK চলার সময় এটা চালু থাকে। " +
                        "ছবি দেখা হলে সেটা Gemini-তে পাঠানো হয়।",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = {
                    context.startActivity(
                        Intent(context, ScreenCaptureActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("স্ক্রিন ছবির অনুমতি দিন")
            }

            if (imageOn) {
                Button(
                    onClick = {
                        ScreenCaptureService.stop(context)
                        imageOn = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("ছবি দেখা বন্ধ করুন")
                }
            }

            Button(
                onClick = {
                    val jpeg = ScreenCaptureService.latestJpeg
                    val size = jpeg?.size ?: 0
                    val screenText = try {
                        ObakScreenReader.readCurrentScreen()
                    } catch (e: Exception) {
                        "লেখা পড়া যায়নি: " + e.javaClass.simpleName
                    }

                    testText = "লেখা পড়ার সেবা: " + (if (isScreenReaderOn(context)) "চালু" else "বন্ধ") + "\n" +
                            "ছবি নেওয়ার সেবা: " + (if (ScreenCaptureService.running) "চালু" else "বন্ধ") + "\n" +
                            "ছবি: " + (if (size > 0) size.toString() + " বাইট আছে" else "কোনো ছবি নেই") + "\n" +
                            "এখন স্ক্রিনের লেখা: " + screenText.take(300)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("পরীক্ষা করুন")
            }

            if (testText.isNotEmpty()) {
                Text(
                    text = testText,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}