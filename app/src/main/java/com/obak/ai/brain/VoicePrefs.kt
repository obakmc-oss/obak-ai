package com.obak.ai.brain

import android.content.Context

/** কণ্ঠ বাছাই ও সংরক্ষণ। নির্বাচিত কণ্ঠ পরের সংযোগে কার্যকর হয়। */
object VoicePrefs {

    private const val FILE = "obak_voice"
    private const val KEY = "voice_name"
    const val DEFAULT = "Achernar"

    data class VoiceOption(val id: String, val label: String)

    val options: List<VoiceOption> = listOf(
        VoiceOption("Achernar", "কোমল (ডিফল্ট)"),
        VoiceOption("Aoede", "হালকা, বাতাসের মতো"),
        VoiceOption("Callirrhoe", "সহজ, শান্ত"),
        VoiceOption("Erinome", "স্পষ্ট"),
        VoiceOption("Laomedeia", "প্রাণবন্ত"),
        VoiceOption("Pulcherrima", "সামনে থেকে বলা ধরন"),
        VoiceOption("Vindemiatrix", "নরম, মৃদু")
    )

    fun get(context: Context): String {
        return try {
            val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getString(KEY, DEFAULT) ?: DEFAULT
            if (options.any { it.id == saved }) saved else DEFAULT
        } catch (e: Exception) {
            DEFAULT
        }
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

    fun labelOf(id: String): String {
        return options.firstOrNull { it.id == id }?.label ?: id
    }
}