package com.obak.ai.brain

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.Timer
import java.util.TimerTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

sealed class LiveResult {
    data class Connected(val model: String, val log: String) : LiveResult()
    data class Failed(val message: String) : LiveResult()
}

object LiveClient {

    private const val LIVE_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    private const val TIMEOUT_MS = 15000L

    private val CANDIDATE_MODELS = listOf(
        "gemini-2.5-flash-native-audio-preview-12-2025",
        "gemini-2.0-flash-live-001",
        "gemini-live-2.5-flash-preview"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun testConnection(apiKey: String, onResult: (LiveResult) -> Unit) {
        val fullLog = StringBuilder()
        tryModel(apiKey, 0, fullLog, onResult)
    }

    private fun tryModel(
        apiKey: String,
        index: Int,
        fullLog: StringBuilder,
        onResult: (LiveResult) -> Unit
    ) {
        if (index >= CANDIDATE_MODELS.size) {
            onResult(LiveResult.Failed(fullLog.toString().trim()))
            return
        }

        val model = CANDIDATE_MODELS[index]
        fullLog.append("\n--- মডেল: " + model + " ---")

        val request = Request.Builder()
            .url(LIVE_URL + "?key=" + apiKey)
            .build()

        val finished = AtomicBoolean(false)
        val timer = Timer()

        val listener = LiveListener(model, fullLog) { success ->
            if (finished.compareAndSet(false, true)) {
                timer.cancel()
                if (success) {
                    onResult(LiveResult.Connected(model, fullLog.toString().trim()))
                } else {
                    tryModel(apiKey, index + 1, fullLog, onResult)
                }
            }
        }

        val socket = client.newWebSocket(request, listener)

        timer.schedule(object : TimerTask() {
            override fun run() {
                if (finished.compareAndSet(false, true)) {
                    fullLog.append("\n[সময় শেষ] setupComplete আসেনি।")
                    socket.cancel()
                    tryModel(apiKey, index + 1, fullLog, onResult)
                }
            }
        }, TIMEOUT_MS)
    }
}

private class LiveListener(
    private val model: String,
    private val log: StringBuilder,
    private val onDone: (Boolean) -> Unit
) : WebSocketListener() {

    override fun onOpen(webSocket: WebSocket, response: Response) {
        log.append("\n[সংযোগ] খোলা, HTTP " + response.code)
        val setup = "{\"setup\": {\"model\": \"models/" + model +
                "\", \"generationConfig\": {\"responseModalities\": [\"AUDIO\"]}}}"
        webSocket.send(setup)
        log.append("\n[পাঠানো] সেটআপ বার্তা")
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        handleBody("টেক্সট", text)
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
        handleBody("বাইনারি", bytes.utf8())
    }

    private fun handleBody(kind: String, body: String) {
        val short = if (body.length > 200) body.substring(0, 200) + "..." else body
        log.append("\n[সার্ভার, " + kind + "] " + short)
        if (body.contains("setupComplete")) {
            onDone(true)
        }
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        val code = if (response != null) response.code.toString() else "কোড নেই"
        log.append("\n[ত্রুটি] " + code + ": " + (t.message ?: ""))
        onDone(false)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        log.append("\n[বন্ধ] কোড " + code + " " + reason)
        onDone(false)
    }
}