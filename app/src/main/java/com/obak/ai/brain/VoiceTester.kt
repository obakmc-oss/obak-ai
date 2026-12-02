package com.obak.ai.brain

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object VoiceTester {

    private const val LIVE_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    private const val MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"
    private const val OUT_RATE = 24000

    /** নির্দিষ্ট কণ্ঠে একটা বাক্য বলিয়ে শোনায়। সময় ও ফলাফল ফেরত দেয়। */
    fun speak(context: Context, voice: String, text: String): String {
        val key = com.obak.ai.brain.GeminiKeyStore(context).getApiKey()
        if (key.isNullOrBlank()) return "আগে Settings এ Gemini key বসান।"

        val start = System.currentTimeMillis()
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val done = CountDownLatch(1)
        val pcm = java.io.ByteArrayOutputStream()
        var error = ""

        val request = Request.Builder().url(LIVE_URL + "?key=" + key).build()
        val socket = client.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                val prebuilt = JSONObject().put("voiceName", voice)
                val speech = JSONObject().put(
                    "voiceConfig", JSONObject().put("prebuiltVoiceConfig", prebuilt)
                )
                val gen = JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", speech)
                val setup = JSONObject()
                    .put("model", "models/$MODEL")
                    .put("generationConfig", gen)
                webSocket.send(JSONObject().put("setup", setup).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handle(webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handle(webSocket, bytes.utf8())
            }

            private fun handle(webSocket: WebSocket, body: String) {
                try {
                    val json = JSONObject(body)
                    if (json.has("setupComplete")) {
                        val part = JSONObject().put("text", text)
                        val turn = JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(part))
                        val content = JSONObject()
                            .put("turns", JSONArray().put(turn))
                            .put("turnComplete", true)
                        webSocket.send(JSONObject().put("clientContent", content).toString())
                    }
                    val sc = json.optJSONObject("serverContent") ?: return
                    val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                            val data = inline.optString("data", "")
                            if (data.isNotEmpty()) {
                                pcm.write(Base64.decode(data, Base64.DEFAULT))
                            }
                        }
                    }
                    if (sc.optBoolean("turnComplete", false) ||
                        sc.optBoolean("generationComplete", false)
                    ) {
                        webSocket.close(1000, "done")
                        done.countDown()
                    }
                } catch (e: Exception) {
                    error = e.message ?: "পার্স ত্রুটি"
                    done.countDown()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                error = (response?.code?.let { "HTTP $it " } ?: "") + (t.message ?: "")
                done.countDown()
            }
        })

        done.await(40, TimeUnit.SECONDS)
        socket.cancel()
        client.dispatcher.executorService.shutdown()

        if (error.isNotEmpty()) return "$voice ত্রুটি: $error"
        val bytes = pcm.toByteArray()
        if (bytes.isEmpty()) return "$voice: কোনো শব্দ আসেনি।"

        val made = System.currentTimeMillis() - start
        play(bytes)
        return "$voice: তৈরি " + made + " ms, বাজছে।"
    }

    private fun play(bytes: ByteArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            OUT_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(OUT_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, bytes.size))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(bytes, 0, bytes.size)
        track.play()
    }
}