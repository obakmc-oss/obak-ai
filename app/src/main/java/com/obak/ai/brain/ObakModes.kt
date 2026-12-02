package com.obak.ai.brain

import android.content.Context

/** মোড: প্রতিটি মোড সহকারীর কথার ধরন ও আচরণ বদলায়। */
object ObakModes {

    private const val FILE = "obak_mode"
    private const val KEY = "mode_id"

    data class Mode(val id: String, val label: String, val instruction: String)

    val all: List<Mode> = listOf(
        Mode("normal", "সাধারণ", ""),
        Mode(
            "study", "পড়াশোনা",
            "ব্যবহারকারী পড়াশোনা করছেন। বিষয়টা ধাপে ধাপে সহজ করে বোঝাবে, মাঝে মাঝে প্রশ্ন করে বোঝা যাচাই করবে, এবং উৎসাহ দেবে।"
        ),
        Mode(
            "sleep", "ঘুমের গল্প",
            "এখন ঘুমের সময়। ধীর, নরম ও ফিসফিস সুরে ছোট একটা শান্ত গল্প বলবে। গল্প শেষে শুভ রাত্রি বলবে। উত্তেজক বিষয় আনবে না।"
        ),
        Mode(
            "work", "কাজের",
            "এটা কাজের সময়। উত্তর হবে সংক্ষিপ্ত, সরাসরি ও গোছানো। অপ্রয়োজনীয় আবেগ বা গল্প এড়াবে।"
        )
    )

    fun current(context: Context): Mode {
        val id = try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getString(KEY, "normal") ?: "normal"
        } catch (e: Exception) {
            "normal"
        }
        return all.firstOrNull { it.id == id } ?: all[0]
    }

    fun set(context: Context, id: String) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, id)
                .apply()
        } catch (e: Exception) {
        }
    }

    /** সংযোগের নির্দেশনায় যোগ হয়। সাধারণ মোডে খালি থাকে। */
    fun instructionOf(context: Context): String {
        val m = current(context)
        if (m.instruction.isEmpty()) return ""
        return "বর্তমান মোড: " + m.label + "। " + m.instruction
    }
}