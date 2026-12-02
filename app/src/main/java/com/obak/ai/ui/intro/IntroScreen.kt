package com.obak.ai.ui.intro

import android.content.Context
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.obak.ai.R
import kotlinx.coroutines.delay
import java.io.File

/**
 * ইনস্টলের পর প্রথমবার মনে রাখার জায়গা।
 * noBackupFilesDir অটো-ব্যাকআপে যায় না, তাই আনইনস্টল করে আবার ইনস্টল করলে ইন্ট্রো আবার দেখাবে।
 */
object IntroStore {
    private const val FLAG_FILE = "intro_seen.flag"

    fun isShown(context: Context): Boolean =
        File(context.noBackupFilesDir, FLAG_FILE).exists()

    fun markShown(context: Context) {
        runCatching { File(context.noBackupFilesDir, FLAG_FILE).createNewFile() }
    }
}

/**
 * OBAK ইন্ট্রো: শুধু লোগো, সাউন্ডসহ, একবার চলে শেষ হয়।
 * ভিডিও ফাইল: res/raw/obak_intro_video.mp4
 */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    val latestOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(finished) {
        if (finished) latestOnFinished()
    }

    // ভিডিও কোনো কারণে না চললেও অ্যাপ যেন আটকে না থাকে
    LaunchedEffect(Unit) {
        delay(7000)
        finished = true
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val metrics = ctx.resources.displayMetrics
            val side = minOf(metrics.widthPixels, metrics.heightPixels)

            FrameLayout(ctx).apply {
                setBackgroundColor(0xFF050A07.toInt())

                val video = VideoView(ctx)
                video.setVideoURI(
                    Uri.parse("android.resource://${ctx.packageName}/${R.raw.obak_intro_video}")
                )
                video.setOnPreparedListener { player ->
                    player.isLooping = false
                    video.start()
                }
                video.setOnCompletionListener { finished = true }
                video.setOnErrorListener { _, _, _ ->
                    finished = true
                    true
                }

                // বর্গাকার ভিডিও, ফোনের ছোট দিকের মাপে মাঝখানে বসবে
                addView(video, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
            }
        }
    )
}