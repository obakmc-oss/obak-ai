package com.obak.ai.brain

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object ModelTester {

    private const val LIVE_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    /** পরীক্ষা করার মডেলের তালিকা। নতুন নাম এলে এখানে যোগ করা যাবে। */
        val CANDIDATES = listOf(
        "gemini-4-neon",
        "gemini-4-hydrogen",
        "gemini-4-carbon",
        "gemini-4-argon",
        "gemini-2.5-flash-native-audio-preview-12-2025"
    )

    data class Result(
        val model: String,
        val connected: Boolean,
        val ms: Long,
        val bengaliReply: String,
        val error: String
    )

    /** একটা মডেল পরীক্ষা করে। সংযোগ, সময়, আর বাংলা উত্তর ফেরত দেয়। */
    fun test(apiKey: String, model: String): Result {
        val start = System.currentTimeMillis()
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val done = CountDownLatch(1)
        var connected = false
        var reply = StringBuilder()
        var error = ""
        var setupDone = false

        val request = Request.Builder().url(LIVE_URL + "?key=" + apiKey).build()
        val socket = client.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                connected = true
                val setup = JSONObject()
                    .put("model", "models/" + model)
                    .put(
                        "generationConfig",
                        JSONObject()
                            .put("responseModalities", JSONArray().put("AUDIO"))
                    )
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
                        setupDone = true
                        val prompt = JSONObject()
                            .put(
                                "clientContent",
                                JSONObject()
                                    .put(
                                        "turns",
                                        JSONArray().put(
                                            JSONObject()
                                                .put("role", "user")
                                                .put(
                                                    "parts",
                                                    JSONArray().put(
                                                        JSONObject().put(
                                                            "text",
                                                            "বাংলায় একটা ছোট বাক্যে বলো, তুমি কেমন আছো।"
                                                        )
                                                    )
                                                )
                                        )
                                    )
                                    .put("turnComplete", true)
                            )
                        webSocket.send(prompt.toString())
                    }
                    val content = json.optJSONObject("serverContent")
                    val turn = content?.optJSONObject("modelTurn")
                    val parts = turn?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val t = parts.optJSONObject(i)?.optString("text", "") ?: ""
                            if (t.isNotEmpty()) reply.append(t)
                        }
                    }
                    if (content?.optBoolean("turnComplete", false) == true) {
                        webSocket.close(1000, "done")
                        done.countDown()
                    }
                } catch (e: Exception) {
                    error = e.message ?: "পার্স ত্রুটি"
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code?.toString() ?: ""
                error = (if (code.isNotEmpty()) "HTTP $code " else "") + (t.message ?: "")
                done.countDown()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                done.countDown()
            }
        })

        done.await(25, TimeUnit.SECONDS)
        socket.cancel()
        client.dispatcher.executorService.shutdown()

        val elapsed = System.currentTimeMillis() - start
        if (!setupDone && error.isEmpty()) error = "সেটআপ সম্পন্ন হয়নি"
        val replyText = reply.toString().trim()
        val bengaliOk = replyText.count { it.code in 0x0980..0x09FF } >= 3
        return Result(
            model = model,
            connected = connected && setupDone,
            ms = elapsed,
            bengaliReply = if (bengaliOk) replyText else "",
            error = error
        )
    }
}