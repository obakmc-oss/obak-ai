package com.obak.ai.brain

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/**
 * দীর্ঘমেয়াদী স্মৃতি: কী নিয়ে কথা হয়েছে, মন কেমন ছিল, আর কোন বিষয় এখনো খোলা আছে।
 * সব ফোনের ভেতরে থাকে, কোথাও পাঠানো হয় না। পরের সেশনে ও পরের দিন ফলো-আপের জন্য ব্যবহার হয়।
 */
object LongMemory {

    private const val PREFS = "obak_longmem"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 60
    private const val KEEP_DAYS = 30L
    private const val OPEN_DAYS = 3L
    private const val DAY_MS = 86_400_000L

    private val FUTURE_WORDS = listOf(
        "কাল ", "কালকে", "পরে ", "করতে হবে", "করব", "যাব", "পরীক্ষা",
        "ইন্টারভিউ", "অপেক্ষা", "আগামী", "সামনের সপ্তাহে", "প্ল্যান"
    )
    private val DONE_WORDS = listOf("হয়ে গেছে", "শেষ হয়েছে", "শেষ করেছি", "হয়ে গেল", "শেষ হলো")
    private val SAD_WORDS = listOf("মন খারাপ", "কষ্ট", "ক্লান্ত", "একা", "কাঁদ", "দুঃখ", "অসুস্থ", "চিন্তায়", "ভালো লাগছে না")
    private val HAPPY_WORDS = listOf("খুশি", "দারুণ", "মজা", "সুখবর", "উত্তেজিত", "ভালো লাগছে")

    class Entry(
        val day: Long,
        val topic: String,
        val mood: String,
        var open: Boolean
    )

    /** ব্যবহারকারী একটা কথা শেষ করলে এটা ডাকা হয়। ছোট বা ফাঁকা কথা বাদ যায়। */
    fun record(context: Context, said: String) {
        val text = said.trim()
        if (text.length < 4) return

        val all = load(context)
        val today = dayIndex(System.currentTimeMillis())

        // "হয়ে গেছে" বললে আগের খোলা বিষয়গুলো বন্ধ হয়
        if (DONE_WORDS.any { text.contains(it) }) {
            all.forEach { it.open = false }
        }

        all.add(
            Entry(
                day = today,
                topic = text.take(140),
                mood = guessMood(text),
                open = FUTURE_WORDS.any { text.contains(it) }
            )
        )

        save(context, cleanup(all, today))
    }

    /** সহকারীর মূল নির্দেশের সঙ্গে যোগ হয়: সাম্প্রতিক কথা, গতকালের মন, খোলা বিষয়। */
    fun promptBlock(context: Context): String {
        val all = load(context)
        if (all.isEmpty()) return ""

        val today = dayIndex(System.currentTimeMillis())
        val parts = mutableListOf<String>()

        val yesterdayMood = all.lastOrNull { it.day == today - 1 && it.mood != "neutral" }?.mood
        if (yesterdayMood == "sad") {
            parts.add("গতকাল ব্যবহারকারীর মন ভালো ছিল না বলে মনে হয়েছিল।")
        } else if (yesterdayMood == "happy") {
            parts.add("গতকাল ব্যবহারকারী খুশি ছিলেন বলে মনে হয়েছিল।")
        }

        val recent = all.filter { it.day >= today - OPEN_DAYS }
            .takeLast(3)
            .map { it.topic }
        if (recent.isNotEmpty()) {
            parts.add("সাম্প্রতিক কথা: " + recent.joinToString(" | ") + "।")
        }

        val open = all.filter { it.open && it.day >= today - OPEN_DAYS }
            .takeLast(2)
            .map { it.topic }
        if (open.isNotEmpty()) {
            parts.add(
                "এখনো খোলা বিষয়: " + open.joinToString(" | ") +
                        "। সুযোগ পেলে স্বাভাবিকভাবে জিজ্ঞেস করবে, জোর করবে না।"
            )
        }

        if (parts.isEmpty()) return ""

        return "দীর্ঘমেয়াদী স্মৃতি (শুধু প্রসঙ্গ হিসেবে ব্যবহার করবে, হুবহু আওড়াবে না): " +
                parts.joinToString(" ")
    }

    /** দৈনিক শুভেচ্ছার সঙ্গে যোগ হয়। গতকালের খোলা বিষয় বা মনের অবস্থা ধরে খোঁজ নেয়। */
    fun followUpLine(context: Context): String {
        val all = load(context)
        val today = dayIndex(System.currentTimeMillis())

        val openYesterday = all.lastOrNull { it.open && it.day == today - 1 }
        if (openYesterday != null) {
            return " এটাও বলো: গতকালের একটা খোলা বিষয় ছিল, " + openYesterday.topic +
                    "। সেটা নিয়ে একটা ছোট প্রশ্ন করো।"
        }

        val sadYesterday = all.lastOrNull { it.day == today - 1 && it.mood == "sad" }
        if (sadYesterday != null) {
            return " এটাও বলো: গতকাল মন ভালো ছিল না মনে হয়েছিল, আজ একটু খোঁজ নাও।"
        }

        return ""
    }

    private fun guessMood(text: String): String {
        return when {
            SAD_WORDS.any { text.contains(it) } -> "sad"
            HAPPY_WORDS.any { text.contains(it) } -> "happy"
            else -> "neutral"
        }
    }

    /** স্থানীয় সময় অনুযায়ী দিনের সংখ্যা। */
    private fun dayIndex(ms: Long): Long {
        val offset = TimeZone.getDefault().getOffset(ms)
        return (ms + offset) / DAY_MS
    }

    private fun cleanup(all: MutableList<Entry>, today: Long): List<Entry> {
        val kept = all.filter { it.day >= today - KEEP_DAYS }
        return if (kept.size > MAX_ENTRIES) kept.takeLast(MAX_ENTRIES) else kept
    }

    private fun load(context: Context): MutableList<Entry> {
        val list = mutableListOf<Entry>()
        try {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "") ?: ""
            if (raw.isEmpty()) return list

            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    Entry(
                        day = o.optLong("day"),
                        topic = o.optString("topic"),
                        mood = o.optString("mood", "neutral"),
                        open = o.optBoolean("open", false)
                    )
                )
            }
        } catch (e: Exception) {
        }
        return list
    }

    private fun save(context: Context, entries: List<Entry>) {
        try {
            val arr = JSONArray()
            for (e in entries) {
                arr.put(
                    JSONObject()
                        .put("day", e.day)
                        .put("topic", e.topic)
                        .put("mood", e.mood)
                        .put("open", e.open)
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, arr.toString())
                .apply()
        } catch (e: Exception) {
        }
    }
}