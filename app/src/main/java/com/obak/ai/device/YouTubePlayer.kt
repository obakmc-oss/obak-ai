package com.obak.ai.device

import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object YouTubePlayer {

    /** ভিডিও খোলার পর চালু করার আগে অপেক্ষা (মিলিসেকেন্ড)। */
    private const val START_WAIT_MS = 2500L

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** ফোনে সংরক্ষিত YouTube key। "YouTube Key" অ্যাপে লেখা হয়। */
    private fun savedKey(context: Context): String {
        return try {
            context.getSharedPreferences("obak_keys", Context.MODE_PRIVATE)
                .getString("youtube_api_key", "")
                ?.trim()
                .orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    /** গানের নাম দিয়ে ভিডিও খুঁজে চালায়। key না থাকলে বা ভিডিও না মিললে সার্চ পেজ খোলে। */
    fun play(context: Context, query: String): String {
        val appCtx = context.applicationContext
        val key = savedKey(appCtx)

        Thread {
            val videoId = if (key.isEmpty()) null else findVideoId(key, query)

            if (videoId != null) {
                openVideo(appCtx, videoId)
                // YouTube অ্যাপ ভিডিও খুললেও অনেক সময় নিজে চালায় না, তাই একটু পরে চালু করার কমান্ড যায়
                Thread.sleep(START_WAIT_MS)
                MediaControl.send(appCtx, "play")
            } else {
                openSearch(appCtx, query)
            }
        }.start()

        return "YouTube এ খোঁজা হচ্ছে: " + query
    }

    /** YouTube Data API থেকে প্রথম উপযুক্ত ভিডিওর ID। লাইভ, Shorts, Mix ও রেডিও বাদ যায়। */
    private fun findVideoId(key: String, query: String): String? {
        return try {
            val q = URLEncoder.encode(query, "UTF-8")
            val url = "https://www.googleapis.com/youtube/v3/search" +
                    "?part=snippet&type=video&videoEmbeddable=true&order=relevance&maxResults=10" +
                    "&q=" + q + "&key=" + key

            val request = Request.Builder().url(url).build()

            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val items = JSONObject(body).optJSONArray("items") ?: return null

                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val id = item.optJSONObject("id")?.optString("videoId", "").orEmpty()
                    val snippet = item.optJSONObject("snippet") ?: continue
                    val live = snippet.optString("liveBroadcastContent", "none")
                    val title = snippet.optString("title", "").lowercase()

                    if (id.isEmpty() || live != "none") continue
                    if (title.contains("mix") || title.contains("radio") || title.contains("shorts")) continue

                    return id
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun openVideo(ctx: Context, id: String) {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:" + id))
        appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(appIntent)
        } catch (e: Exception) {
            openUrl(ctx, "https://www.youtube.com/watch?v=" + id)
        }
    }

    private fun openSearch(ctx: Context, query: String) {
        val q = URLEncoder.encode(query, "UTF-8")
        openUrl(ctx, "https://www.youtube.com/results?search_query=" + q)
    }

    private fun openUrl(ctx: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
        }
    }
}