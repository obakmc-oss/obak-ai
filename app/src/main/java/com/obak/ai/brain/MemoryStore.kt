package com.obak.ai.brain

import android.content.Context
import org.json.JSONArray

/** মেমোরি কোথায় জমা হবে। এখন ফোনে; পরে ক্লাউডের জন্য নতুন একটি ব্যাকএন্ড লিখে এখানে বদলালেই হবে। */
interface MemoryBackend {
    fun load(): List<String>
    fun save(items: List<String>)
}

class LocalMemoryBackend(private val context: Context) : MemoryBackend {

    private val file = "obak_memory"
    private val key = "items"

    override fun load(): List<String> {
        return try {
            val raw = context.getSharedPreferences(file, Context.MODE_PRIVATE)
                .getString(key, null) ?: return emptyList()
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it, "") }.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    override fun save(items: List<String>) {
        try {
            val arr = JSONArray()
            items.forEach { arr.put(it) }
            context.getSharedPreferences(file, Context.MODE_PRIVATE)
                .edit()
                .putString(key, arr.toString())
                .apply()
        } catch (e: Exception) {
        }
    }
}

object ObakMemory {

    private const val MAX_ITEMS = 100

    private fun store(context: Context): MemoryBackend =
        LocalMemoryBackend(context.applicationContext)

    fun all(context: Context): List<String> = store(context).load()

    fun add(context: Context, text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "কী মনে রাখতে হবে বোঝা যায়নি।"

        val items = store(context).load().toMutableList()
        if (items.any { it.equals(clean, ignoreCase = true) }) {
            return "এটা আগে থেকেই মনে আছে।"
        }

        items.add(clean)
        while (items.size > MAX_ITEMS) items.removeAt(0)
        store(context).save(items)
        return "মনে রাখলাম।"
    }

    fun forget(context: Context, text: String): String {
        val key = text.trim()
        if (key.isEmpty()) return "কী ভুলতে হবে বোঝা যায়নি।"

        val items = store(context).load()
        val kept = items.filterNot { it.contains(key, ignoreCase = true) }
        if (kept.size == items.size) return "এই নামে কিছু মনে নেই।"

        store(context).save(kept)
        return "ভুলে গেলাম।"
    }

    fun removeAt(context: Context, index: Int) {
        val items = store(context).load().toMutableList()
        if (index in items.indices) {
            items.removeAt(index)
            store(context).save(items)
        }
    }

    fun clear(context: Context) {
        store(context).save(emptyList())
    }

    /** সংযোগের সময় সহকারীর নির্দেশনায় যোগ হয়। নতুন মেমোরি পরের সংযোগ থেকে কার্যকর হবে। */
    fun promptBlock(context: Context): String {
        val rules =
            "তোমার স্মৃতি: ব্যবহারকারী যা মনে রাখতে বলবেন, তা save_memory ফাংশনে সংরক্ষণ করবে। " +
                    "ভুলতে বললে forget_memory ডাকবে। " +
                    "আগের তথ্য প্রাসঙ্গিক হলে স্বাভাবিকভাবে ব্যবহার করবে, কিন্তু জোর করে উল্লেখ করবে না।"

        val items = all(context)
        if (items.isEmpty()) return rules

        return rules + " এখন যা জানো: " + items.joinToString(" | ")
    }
}