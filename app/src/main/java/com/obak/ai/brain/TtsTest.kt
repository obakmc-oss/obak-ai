package com.obak.ai.brain

import android.content.Context
import android.media.MediaPlayer
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

object TtsTest {

    private const val MODEL = "gemini-3.8-flash-lite-tts"

    private const val STYLE = "ধীরে, খুব নরম, মায়াবী ও আদরের সুরে, হালকা হাসি মিশিয়ে বলো: "

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** একটা প্রিবিল্ট কণ্ঠে বাক্যটি বলিয়ে বাজায়। সময় ও ফলাফল ফেরত দেয়। */
    fun speakAndTime(context: Context, apiKey: String, voice: String, text: String): String {
        val start = System.currentTimeMillis()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
                MODEL + ":generateContent?key=" + apiKey

        val textPart = JSONObject().put("text", STYLE + text)
        val content = JSONObject().put("parts", JSONArray().put(textPart))

        val prebuilt = JSONObject().put("voiceName", voice)
        val voiceConfig = JSONObject().put("prebuiltVoiceConfig", prebuilt)
        val speechConfig = JSONObject().put("voiceConfig", voiceConfig)
        val generation = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", speechConfig)

        val bodyJson = JSONObject()
            .put("contents", JSONArray().put(content))
            .put("generationConfig", generation)
            .toString()

        val body = bodyJson.toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(url).post(body).build()

        return try {
            http.newCall(request).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    return voice + " ত্রুটি: HTTP " + resp.code + " " + raw.take(160)
                }
                val json = JSONObject(raw)
                val parts = json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: return voice + ": কোনো শব্দ আসেনি।"
                var pcm: ByteArray? = null
                for (i in 0 until parts.length()) {
                    val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    val data = inline.optString("data", "")
                    if (data.isNotEmpty()) pcm = Base64.decode(data, Base64.DEFAULT)
                }
                val bytes = pcm ?: return voice + ": শব্দের তথ্য পাওয়া যায়নি।"
                val made = System.currentTimeMillis() - start
                play(context, voice, bytes)
                voice + ": তৈরি " + made + " ms, বাজছে।"
            }
        } catch (e: Exception) {
            voice + " ত্রুটি: " + (e.message ?: "অজানা")
        }
    }

    /** PCM (24kHz, 16bit, mono) কে WAV হিসেবে বাজায়। */
    private fun play(context: Context, voice: String, pcm: ByteArray) {
        val wav = File(context.cacheDir, "tts_" + voice + ".wav")
        wav.writeBytes(wavHeader(pcm.size, 24000, 1, 16) + pcm)
        val player = MediaPlayer()
        player.setDataSource(wav.absolutePath)
        player.prepare()
        player.start()
    }

    private fun wavHeader(dataLen: Int, sampleRate: Int, channels: Int, bits: Int): ByteArray {
        val byteRate = sampleRate * channels * bits / 8
        val blockAlign = channels * bits / 8
        val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray())
        h.putInt(36 + dataLen)
        h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray())
        h.putInt(16)
        h.putShort(1)
        h.putShort(channels.toShort())
        h.putInt(sampleRate)
        h.putInt(byteRate)
        h.putShort(blockAlign.toShort())
        h.putShort(bits.toShort())
        h.put("data".toByteArray())
        h.putInt(dataLen)
        return h.array()
    }
}