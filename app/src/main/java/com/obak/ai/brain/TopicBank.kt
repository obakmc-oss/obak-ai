package com.obak.ai.brain

import android.content.Context

/**
 * নিজে থেকে তোলার মতো বিষয়ের তালিকা: মজার খবর, প্রযুক্তি, পরিকল্পনা, ধাঁধা,
 * গভীর প্রশ্ন ও হঠাৎ মজার প্রশ্ন। সাম্প্রতিক বিষয় মনে রেখে একই বিষয় বারবার আসতে দেয় না।
 */
object TopicBank {

    private const val PREFS = "obak_topics"
    private const val KEY = "recent"
    private const val RECENT_LIMIT = 6

    enum class Kind { FUN, TECH, PLAN, PUZZLE, DEEP, SURPRISE }

    class Topic(val id: String, val kind: Kind, val line: String)

    private val all = listOf(
        Topic("fun1", Kind.FUN, "একটা ছোট মজার কৌতুক বলো, তারপর জিজ্ঞেস করো তিনি হেসেছেন কিনা।"),
        Topic("fun2", Kind.FUN, "জিজ্ঞেস করো তাঁর সবচেয়ে মজার স্মৃতি কোনটা।"),
        Topic("fun3", Kind.FUN, "একটা হালকা প্রশ্ন করো: যদি এক দিনের জন্য কোনো প্রাণী হতে পারতে, কোনটা হতে?"),
        Topic("tech1", Kind.TECH, "নতুন প্রযুক্তি বা ফোনের একটা ছোট তথ্য বলো, তারপর জিজ্ঞেস করো তিনি এটা জানতেন কিনা।"),
        Topic("tech2", Kind.TECH, "জিজ্ঞেস করো তিনি সবচেয়ে বেশি কোন অ্যাপ ব্যবহার করেন, আর কেন।"),
        Topic("tech3", Kind.TECH, "একটা সহজ বিজ্ঞানের মজার তথ্য বলো, আর তাঁর মতামত জানতে চাও।"),
        Topic("plan1", Kind.PLAN, "জিজ্ঞেস করো আজ বা কাল তাঁর কোনো ছোট পরিকল্পনা আছে কিনা।"),
        Topic("plan2", Kind.PLAN, "জিজ্ঞেস করো সপ্তাহান্তে তিনি কী করতে ভালোবাসেন।"),
        Topic("plan3", Kind.PLAN, "জিজ্ঞেস করো সামনে কোনো ছোট লক্ষ্য নিয়ে কাজ করছেন কিনা।"),
        Topic("puzzle1", Kind.PUZZLE, "একটা সহজ বাংলা ধাঁধা বলো আর উত্তর জিজ্ঞেস করো। উত্তর বলার আগে একটু সময় দাও।"),
        Topic("puzzle2", Kind.PUZZLE, "একটা ছোট যুক্তির প্রশ্ন করো আর উত্তর জানতে চাও।"),
        Topic("deep1", Kind.DEEP, "জিজ্ঞেস করো তিনি সবচেয়ে কোন ইচ্ছা নিয়ে ভাবেন।"),
        Topic("deep2", Kind.DEEP, "জিজ্ঞেস করো তাঁর কাছে সুখ কী মনে হয়।"),
        Topic("deep3", Kind.DEEP, "জিজ্ঞেস করো কোন স্বপ্নটা তিনি এখনো পূরণ করতে চান।"),
        Topic("surprise1", Kind.SURPRISE, "হঠাৎ একটা অদ্ভুত কিন্তু মজার প্রশ্ন করো, যেমন: যদি এক ঘণ্টার জন্য অদৃশ্য হতে পারতে, কী করতে?"),
        Topic("surprise2", Kind.SURPRISE, "হঠাৎ জিজ্ঞেস করো তাঁর জীবনের সবচেয়ে ছোট কিন্তু সুন্দর মুহূর্ত কোনটা।"),
        Topic("surprise3", Kind.SURPRISE, "হঠাৎ জিজ্ঞেস করো আজ রাতে শোনার মতো একটা গান হলে কোনটা শুনবেন।"),
        Topic("surprise4", Kind.SURPRISE, "হঠাৎ জিজ্ঞেস করো তাঁর এখন মনের অবস্থা কোন রঙের মতো লাগছে।")
    )

    /** নতুন একটা বিষয় বেছে নেয়। আগের কয়েকটা বিষয় বাদ যায়। */
    fun pick(context: Context): String {
        val recent = recentIds(context)
        val pool = all.filter { it.id !in recent }.ifEmpty { all }
        val chosen = pool.random()
        remember(context, chosen.id, recent)
        return chosen.line
    }

    private fun recentIds(context: Context): List<String> {
        return try {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "") ?: ""
            raw.split(",").filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun remember(context: Context, id: String, recent: List<String>) {
        try {
            val updated = (recent + id).takeLast(RECENT_LIMIT).joinToString(",")
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, updated)
                .apply()
        } catch (e: Exception) {
        }
    }
}