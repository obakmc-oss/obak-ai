package com.obak.ai.brain

import android.content.Context
import org.json.JSONArray

/**
 * ব্যবহারকারীর নিজের লক্ষ্য ও শেখার ইচ্ছা ফোনে জমা থাকে।
 * সহকারী মাঝে মাঝে স্বাভাবিকভাবে অগ্রগতি জিজ্ঞেস করে ও উৎসাহ দেয়।
 */
object GrowthGoals {

    private const val PREFS = "obak_goals"
    private const val KEY = "goals"
    private const val MAX_GOALS = 5

    private val GOAL_WORDS = listOf(
        "আমার লক্ষ্য", "শিখতে চাই", "হতে চাই", "করতে চাই",
        "জিততে চাই", "পারতে চাই", "আমার স্বপ্ন"
    )

    /** ব্যবহারকারী একটা কথা শেষ করলে এটা ডাকা হয়। লক্ষ্যের মতো কথা না হলে কিছু করে না। */
    fun record(context: Context, said: String) {
        val text = said.trim()
        if (text.length < 8) return
        if (GOAL_WORDS.none { text.contains(it) }) return

        val goals = load(context).toMutableList()
        val clip = text.take(140)
        if (goals.contains(clip)) return

        goals.add(clip)
        save(context, goals.takeLast(MAX_GOALS))
    }

    /** সহকারীর নির্দেশে যোগ হয়। লক্ষ্য না থাকলে খালি। */
    fun promptBlock(context: Context): String {
        val goals = load(context)
        if (goals.isEmpty()) return ""

        return "ব্যবহারকারীর নিজের লক্ষ্য ও ইচ্ছা: " + goals.joinToString(" | ") + "। " +
                "মাঝে মাঝে স্বাভাবিকভাবে অগ্রগতি জিজ্ঞেস করবে এবং উৎসাহ দেবে। " +
                "প্রতিবার নয়, আর উপদেশের সুরে বলবে না।"
    }

    private fun load(context: Context): List<String> {
        val list = mutableListOf<String>()
        try {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "") ?: ""
            if (raw.isEmpty()) return list

            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotEmpty()) list.add(s)
            }
        } catch (e: Exception) {
        }
        return list
    }

    private fun save(context: Context, goals: List<String>) {
        try {
            val arr = JSONArray()
            for (g in goals) arr.put(g)

            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, arr.toString())
                .apply()
        } catch (e: Exception) {
        }
    }
}