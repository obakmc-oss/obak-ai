package com.obak.ai.brain

import android.content.Context
import android.media.MediaPlayer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

object ElevenTest {

    /** এখানে ElevenLabs API key বসান, দুই উদ্ধৃতি চিহ্নের ভেতরে। */
    private const val API_KEY = "sk_f246de6ad6dccea471178cae9519e1a6713fa1a0c4c38965"

    /** কণ্ঠের ID। ElevenLabs এর কণ্ঠ তালিকা থেকে বাংলা-সমর্থিত একটি বসাতে পারেন। */
    private const val VOICE_ID = "21m00Tcm4TlvDq8ikWAM"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** বাক্যটি কণ্ঠে বদলে বাজায় এবং কত সময় লাগল ফেরত দেয়। */
    fun speakAndTime(context: Context, text: String): String {
        if (API_KEY.startsWith("এখানে")) return "ElevenLabs key বসানো হয়নি।"
        val start = System.currentTimeMillis()
        val body = JSONObject()
            .put("text", text)
            .put("model_id", "eleven_multilingual_v2")
            .toString()
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/" + VOICE_ID)
            .addHeader("xi-api-key", API_KEY)
            .addHeader("Accept", "audio/mpeg")
            .post(body)
            .build()
        return try {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return "ElevenLabs ত্রুটি: HTTP " + resp.code
                }
                val bytes = resp.body?.bytes() ?: return "খালি উত্তর এসেছে।"
                val made = System.currentTimeMillis() - start
                val file = File(context.cacheDir, "eleven_test.mp3")
                file.writeBytes(bytes)
                val player = MediaPlayer()
                player.setDataSource(file.absolutePath)
                player.prepare()
                player.start()
                "কণ্ঠ তৈরি হলো: " + made + " ms, বাজছে।"
            }
        } catch (e: Exception) {
            "ত্রুটি: " + (e.message ?: "অজানা")
        }
    }
}