package com.obak.ai.device

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.view.KeyEvent

object MediaControl {

    /** play, pause, next, previous কমান্ড চালায়। */
    fun send(context: Context, command: String): String {
        val keyCode = when (command) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> return "এই কমান্ড চেনা যায়নি।"
        }

        val controller = pickController(context, command)
        if (controller != null) {
            val controls = controller.transportControls
            when (command) {
                "play" -> controls?.play()
                "pause" -> controls?.pause()
                "next" -> controls?.skipToNext()
                "previous" -> controls?.skipToPrevious()
            }
            return message(command)
        }

        // কোনো মিডিয়া সেশন না পেলে ফোনের মিডিয়া বোতামের সংকেত পাঠানো হয়
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            message(command)
        } catch (e: Exception) {
            "মিডিয়া নিয়ন্ত্রণ করা যায়নি।"
        }
    }

    /** উপযুক্ত মিডিয়া সেশন বেছে নেয়। না পেলে null দেয়। */
    private fun pickController(context: Context, command: String): MediaController? {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return null
        val listenerName = ComponentName(context, MediaListenerService::class.java)
        val sessions: List<MediaController> = try {
            manager.getActiveSessions(listenerName)
        } catch (e: SecurityException) {
            return null
        }
        if (sessions.isEmpty()) return null

        // চালানোর জন্য থামা সেশন, বাকিগুলোর জন্য চলমান সেশন খোঁজা হয়
        val preferred = sessions.firstOrNull { c ->
            val state = c.playbackState?.state
            if (command == "play") {
                state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED
            } else {
                state == PlaybackState.STATE_PLAYING
            }
        }
        return preferred ?: sessions[0]
    }

    private fun message(command: String): String {
        return when (command) {
            "play" -> "গান চালানো হয়েছে।"
            "pause" -> "গান থামানো হয়েছে।"
            "next" -> "পরের গান চালানো হয়েছে।"
            "previous" -> "আগের গান চালানো হয়েছে।"
            else -> "এই কমান্ড চেনা যায়নি।"
        }
    }
}