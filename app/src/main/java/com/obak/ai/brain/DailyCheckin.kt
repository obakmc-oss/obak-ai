package com.obak.ai.brain

import android.content.Context
import java.util.Calendar

/** দিনের চার সময়ে শুভেচ্ছা: সকাল, দুপুর, সন্ধ্যা, রাত। প্রতিটি সময়ে দিনে একবার। */
object DailyCheckin {

    enum class Slot(val id: String, val fromHour: Int, val toHour: Int, val label: String) {
        MORNING("morning", 7, 11, "সকাল"),
        NOON("noon", 12, 14, "দুপুর"),
        EVENING("evening", 17, 19, "সন্ধ্যা"),
        NIGHT("night", 20, 22, "রাত")
    }

    private const val PREFS = "obak_checkin"

    /** এই মুহূর্তে কোন শুভেচ্ছার সময় চলছে, আর আজ সেটা আগে বলা হয়নি কিনা। */
    fun dueSlot(context: Context): Slot? {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val slot = Slot.values().firstOrNull { hour in it.fromHour..it.toHour } ?: return null
        return if (alreadyDone(context, slot)) null else slot
    }

    fun markDone(context: Context, slot: Slot) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(slot.id, today())
                .apply()
        } catch (e: Exception) {
        }
    }

    private fun alreadyDone(context: Context, slot: Slot): Boolean {
        return try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(slot.id, "") == today()
        } catch (e: Exception) {
            false
        }
    }

    private fun today(): String {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR).toString() + "-" +
                (c.get(Calendar.MONTH) + 1) + "-" +
                c.get(Calendar.DAY_OF_MONTH)
    }

    /** ওই সময়ের জন্য সহকারীকে দেওয়া নির্দেশ। */
    fun prompt(slot: Slot): String {
        val hint = when (slot) {
            Slot.MORNING -> "সুপ্রভাত জানাও, আর জিজ্ঞেস করো রাতে ঘুম কেমন হলো বা আজকের পরিকল্পনা কী।"
            Slot.NOON -> "দুপুরের খাবার বা বিশ্রামের কথা জিজ্ঞেস করো, সকালের কাজ কেমন গেল।"
            Slot.EVENING -> "শুভ সন্ধ্যা জানাও, আর জিজ্ঞেস করো দিনটা কেমন কাটলো।"
            Slot.NIGHT -> "শুভ রাত্রি জানাও, আর জিজ্ঞেস করো আজকের দিনে কোন ভালো মুহূর্তটা ছিল।"
        }

        return "এখন " + slot.label + "ের সময়। ব্যবহারকারীকে ছোট ও আন্তরিকভাবে একটা শুভেচ্ছা দাও। " +
                hint + " এক বা দুই বাক্য। শুধু বাংলায় বলো। অন্য কিছু যোগ করো না।"
    }
}