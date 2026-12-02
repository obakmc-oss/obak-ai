package com.obak.ai.brain

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** জটিল প্রশ্নের জন্য টেক্সট মডেলে গভীর বিশ্লেষণ। ভয়েসে ফেরত যায় সংক্ষিপ্ত উত্তর। */
object DeepThink {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** এই key-তে যে মডেলগুলো চলে, তার তালিকা। একবার নিলে আবার নেওয়া হয় না। */
    @Volatile private var cachedModels: List<String> = emptyList()

    /** এটি পটভূমির থ্রেডে ডাকা হয়, মূল স্ক্রিন আটকায় না। */
    fun ask(apiKey: String, question: String): String {
        return try {
            val models = candidateModels(apiKey)
            if (models.isEmpty()) return "এই key দিয়ে কোনো মডেল পাওয়া যায়নি।"

            var lastCode = 0
            for (model in models) {
                val result = generate(apiKey, model, question)
                if (result.first == 200 && result.second.isNotEmpty()) return result.second
                lastCode = result.first
            }

            "এখন গভীর বিশ্লেষণ করা যাচ্ছে না, ত্রুটি " + lastCode
        } catch (e: Exception) {
            "এখন গভীর বিশ্লেষণ করা যাচ্ছে না।"
        }
    }

    /** এই key-তে generateContent চালানো যায় এমন flash মডেলের তালিকা, নতুনটা আগে। */
    private fun candidateModels(apiKey: String): List<String> {
        if (cachedModels.isNotEmpty()) return cachedModels

        val list = mutableListOf<String>()
        val excluded = listOf("live", "audio", "tts", "image", "embedding", "robotics", "computer")

        try {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    val arr = JSONObject(raw).optJSONArray("models") ?: JSONArray()

                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val name = m.optString("name", "").removePrefix("models/")
                        val methods = m.optJSONArray("supportedGenerationMethods") ?: continue

                        var canGenerate = false
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") canGenerate = true
                        }

                        if (canGenerate && name.contains("flash") && excluded.none { name.contains(it) }) {
                            list.add(name)
                        }
                    }
                }
            }
        } catch (e: Exception) {
        }

        val sorted = list.sortedDescending()
        if (sorted.isEmpty()) return listOf("gemini-flash-latest", "gemini-2.5-flash")

        cachedModels = sorted
        return sorted
    }

    /** একটি মডেলে প্রশ্ন পাঠায়। ফল: (HTTP কোড, উত্তরের লেখা)। */
    private fun generate(apiKey: String, model: String, question: String): Pair<Int, String> {
        return try {
            val prompt =
                "নিচের প্রশ্নের উত্তর সহজ বাংলায় দাও। ভালোভাবে বিশ্লেষণ করে মূল কথাটা লেখো। " +
                        "উত্তর ৫ বাক্যের মধ্যে রাখো, তালিকা বা চিহ্ন ব্যবহার করো না।\n\nপ্রশ্ন: " + question

            val part = JSONObject().put("text", prompt)
            val content = JSONObject().put("parts", JSONArray().put(part))
            val genConfig = JSONObject()
                .put("maxOutputTokens", 400)
                .put("temperature", 0.6)
            val body = JSONObject()
                .put("contents", JSONArray().put(content))
                .put("generationConfig", genConfig)

            val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
                    model + ":generateContent?key=" + apiKey

            val request = Request.Builder()
                .url(url)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return Pair(resp.code, "")

                val raw = resp.body?.string().orEmpty()
                val text = JSONObject(raw)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text", "")
                    ?.trim()
                    .orEmpty()

                Pair(200, text)
            }
        } catch (e: Exception) {
            Pair(0, "")
        }
    }
}