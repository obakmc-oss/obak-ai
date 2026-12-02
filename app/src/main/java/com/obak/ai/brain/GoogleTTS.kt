package com.obak.ai.brain

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Google Cloud Text-to-Speech API ব্যবহার করে বাংলা নারী কণ্ঠে natural sounding speech তৈরি করে।
 * 
 * বৈশিষ্ট্য:
 * - খুবই natural sounding বাংলা নারী কণ্ঠ
 * - আবেগ ও টোন নিয়ন্ত্রণ
 * - Free tier: মাসে ১ মিলিয়ন ক্যারেক্টার
 * 
 * Setup:
 * 1. Google Cloud Console এ যান: https://console.cloud.google.com
 * 2. নতুন প্রজেক্ট তৈরি করুন
 * 3. Text-to-Speech API enable করুন
 * 4. API Key তৈরি করুন (Credentials > Create Credentials > API Key)
 * 5. সেই API key এখানে ব্যবহার করুন
 */
class GoogleTTS(
    private val apiKey: String,
    private val context: Context
) {

    companion object {
        private const val TTS_URL = "https://texttospeech.googleapis.com/v1/text:synthesize"
        private const val SAMPLE_RATE = 24000
        
        /**
         * বাংলা ভয়েস অপশন:
         * - bn-IN-Wavenet-A: নারী কণ্ঠ, খুবই natural (WaveNet quality)
         * - bn-IN-Wavenet-B: পুরুষ কণ্ঠ
         * - bn-IN-Standard-A: নারী কণ্ঠ, ভালো কোয়ালিটি (সস্তা)
         * - bn-IN-Standard-B: পুরুষ কণ্ঠ
         */
        private const val VOICE_NAME = "bn-IN-Wavenet-A" // সবচেয়ে ভালো বাংলা নারী কণ্ঠ
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var audioTrack: AudioTrack? = null
    private var isPlaying = false

    /**
     * বাংলা টেক্সট থেকে speech তৈরি করে এবং বাজায়।
     * 
     * @param text বাংলায় যা বলতে হবে
     * @param pitch গলার উচ্চতা (-20.0 থেকে 20.0, default: 0.0)
     * @param speed কথা বলার গতি (0.25 থেকে 4.0, default: 1.0)
     * @param onStart speech শুরু হলে call হয়
     * @param onComplete speech শেষ হলে call হয়
     * @param onError ত্রুটি হলে call হয় (error message সহ)
     */
    suspend fun speak(
        text: String,
        pitch: Double = 2.0,          // একটু উঁচু গলা, মেয়েলি সুর
        speed: Double = 1.05,         // সামান্য দ্রুত, স্বাভাবিক মানুষের মতো
        onStart: (() -> Unit)? = null,
        onComplete: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onError?.invoke("টেক্সট খালি")
            return
        }

        try {
            // API request তৈরি
            val requestBody = buildRequest(text, pitch, speed)
            val request = Request.Builder()
                .url("$TTS_URL?key=$apiKey")
                .post(requestBody.toRequestBody("application/json".toMediaType()))
                .build()

            // API call করো
            val response = withContext(Dispatchers.IO) {
                client.newCall(request).execute()
            }

            if (!response.isSuccessful) {
                val errorBody = response.body?.string() ?: "Unknown error"
                onError?.invoke("TTS API ত্রুটি: ${response.code} - $errorBody")
                return
            }

            // Audio data parse করো
            val responseBody = response.body?.string()
            if (responseBody == null) {
                onError?.invoke("Response body খালি")
                return
            }

            val json = JSONObject(responseBody)
            val audioContent = json.optString("audioContent", "")
            if (audioContent.isEmpty()) {
                onError?.invoke("Audio content পাওয়া যায়নি")
                return
            }

            // Base64 decode করে audio data পাও
            val audioData = Base64.decode(audioContent, Base64.DEFAULT)

            // Audio play করো
            onStart?.invoke()
            playAudio(audioData)
            onComplete?.invoke()

        } catch (e: Exception) {
            onError?.invoke("ত্রুটি: ${e.message}")
        }
    }

    /**
     * API request JSON তৈরি করে।
     */
    private fun buildRequest(text: String, pitch: Double, speed: Double): String {
        val json = JSONObject()
        
        // Input text
        json.put("input", JSONObject().put("text", text))
        
        // Voice configuration
        val voice = JSONObject()
            .put("languageCode", "bn-IN")
            .put("name", VOICE_NAME)
        json.put("voice", voice)
        
        // Audio configuration
        val audioConfig = JSONObject()
            .put("audioEncoding", "LINEAR16")
            .put("sampleRateHertz", SAMPLE_RATE)
            .put("pitch", pitch)
            .put("speakingRate", speed)
        json.put("audioConfig", audioConfig)
        
        return json.toString()
    }

    /**
     * Raw audio data play করে।
     */
    private suspend fun playAudio(audioData: ByteArray) = withContext(Dispatchers.IO) {
        stopAudio() // আগের audio বন্ধ করো

        val minBufferSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        val bufferSize = maxOf(minBufferSize, audioData.size)

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack?.let { track ->
            track.write(audioData, 0, audioData.size)
            isPlaying = true
            track.play()
            
            // Audio শেষ না হওয়া পর্যন্ত wait করো
            while (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                Thread.sleep(50)
            }
            
            isPlaying = false
        }
    }

    /**
     * বর্তমান audio বন্ধ করে।
     */
    fun stopAudio() {
        audioTrack?.let { track ->
            if (isPlaying) {
                try {
                    track.stop()
                } catch (e: IllegalStateException) {
                    // Already stopped
                }
            }
            track.release()
        }
        audioTrack = null
        isPlaying = false
    }

    /**
     * Resource cleanup করো।
     */
    fun release() {
        stopAudio()
    }
}
