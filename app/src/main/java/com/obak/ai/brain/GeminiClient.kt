package com.obak.ai.brain

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed class GeminiResult {
    data class Success(val text: String) : GeminiResult()
    data class Failure(val message: String) : GeminiResult()
}

object GeminiClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
    private const val MAX_TRIES = 3

    /** Blocking network call. Must be called from a background thread. */
    fun generate(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userText: String
    ): GeminiResult {
        var last: GeminiResult = GeminiResult.Failure("অজানা সমস্যা")

        for (attempt in 1..MAX_TRIES) {
            last = callOnce(apiKey, model, systemPrompt, userText)
            if (last is GeminiResult.Success) return last

            val retryable = last is GeminiResult.Failure && isRetryable(last.message)
            if (!retryable || attempt == MAX_TRIES) return last

            // সাময়িক ব্যস্ততায় কিছুক্ষণ অপেক্ষা করে আবার চেষ্টা
            Thread.sleep(2_000L * attempt)
        }
        return last
    }

    private fun isRetryable(message: String): Boolean =
        message.contains("(503)") || message.contains("(429)")

    private fun callOnce(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userText: String
    ): GeminiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$BASE_URL$model:generateContent")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            val body = JSONObject().apply {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", userText))
                            )
                    )
                )
            }

            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            when (code) {
                in 200..299 -> {
                    val text = JSONObject(raw)
                        .getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                    GeminiResult.Success(text.trim())
                }
                400 -> GeminiResult.Failure("অনুরোধ ঠিক নেই (400)। মডেলের নাম বা সেটিংস যাচাই করুন।")
                401, 403 -> GeminiResult.Failure("API key গ্রহণ হয়নি ($code)। নতুন key বসিয়ে আবার চেষ্টা করুন।")
                404 -> GeminiResult.Failure("এই মডেলটি পাওয়া যাচ্ছে না (404)। মডেলের নাম বদলান।")
                429 -> GeminiResult.Failure("অনেক বেশি অনুরোধ হয়ে গেছে (429)। কিছুক্ষণ পর চেষ্টা করুন।")
                503 -> GeminiResult.Failure("এই মডেলে এখন ভিড় বেশি (503)। সাময়িক, কিছুক্ষণ পর আবার চেষ্টা করুন।")
                else -> GeminiResult.Failure("সার্ভার ত্রুটি ($code): ${raw.take(200)}")
            }
        } catch (e: UnknownHostException) {
            GeminiResult.Failure("ইন্টারনেট সংযোগ বা DNS সমস্যা। Wi-Fi বা mobile data চেক করুন।")
        } catch (e: SocketTimeoutException) {
            GeminiResult.Failure("সময় শেষ হয়ে গেছে (timeout)। নেটওয়ার্ক ধীর, আবার চেষ্টা করুন।")
        } catch (e: javax.net.ssl.SSLException) {
            GeminiResult.Failure("নিরাপদ সংযোগে সমস্যা (SSL)। ফোনের তারিখ ও সময় ঠিক আছে কিনা দেখুন।")
        } catch (e: Exception) {
            GeminiResult.Failure("অজানা সমস্যা: ${e.javaClass.simpleName} ${e.message ?: ""}")
        } finally {
            conn?.disconnect()
        }
    }
}