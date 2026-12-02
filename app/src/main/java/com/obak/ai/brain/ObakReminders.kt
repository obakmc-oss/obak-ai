package com.obak.ai.brain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Reminder(val id: Int, val text: String, val at: Long)

/** রিমাইন্ডার: নির্দিষ্ট সময়ে অ্যালার্মের মতো বাজে (ObakAlarm দিয়ে)। */
object ObakReminders {

    private const val FILE = "obak_reminders"
    private const val KEY = "items"
    const val EXTRA_TEXT = "text"
    const val EXTRA_ID = "id"

    fun list(context: Context): List<Reminder> {
        return try {
            val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getString(KEY, null) ?: return emptyList()
            val arr = JSONArray(raw)
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                Reminder(o.getInt("id"), o.getString("text"), o.getLong("at"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(context: Context, items: List<Reminder>) {
        try {
            val arr = JSONArray()
            items.forEach { r ->
                arr.put(JSONObject().put("id", r.id).put("text", r.text).put("at", r.at))
            }
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, arr.toString())
                .apply()
        } catch (e: Exception) {
        }
    }

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** সময় পার হয়ে গেলে পরের দিনের জন্য সেট হয়। */
    fun add(context: Context, text: String, hour: Int, minute: Int): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "রিমাইন্ডারের লেখা বোঝা যায়নি।"

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val at = cal.timeInMillis
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()

        val items = list(context).toMutableList()
        items.add(Reminder(id, clean, at))
        save(context, items)

        val pi = pendingIntent(context, id, clean)
        val am = context.getSystemService(AlarmManager::class.java)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }

        val timeText = String.format("%02d:%02d", hour, minute)
        val note = if (canNotify(context)) "" else " নোটিফিকেশনের অনুমতি দিন, নইলে বাজার বার্তা দেখাবে না।"
        return "রিমাইন্ডার সেট হলো, " + timeText + ": " + clean + "।" + note
    }

    fun removeById(context: Context, id: Int, text: String) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pendingIntent(context, id, text))
        save(context, list(context).filterNot { it.id == id })
    }

    /** কথায় বলা লেখার মিলে যাওয়া রিমাইন্ডার বাতিল করে। */
    fun cancel(context: Context, keyword: String): String {
        val key = keyword.trim()
        if (key.isEmpty()) return "কোন রিমাইন্ডার বাতিল হবে বোঝা যায়নি।"

        val target = list(context).filter { it.text.contains(key, ignoreCase = true) }
        if (target.isEmpty()) return "এই নামে কোনো রিমাইন্ডার নেই।"

        target.forEach { removeById(context, it.id, it.text) }
        return "বাতিল করা হলো: " + target.size + "টি রিমাইন্ডার।"
    }

    private fun pendingIntent(context: Context, id: Int, text: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_TEXT, text)
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** সময় হলে রিসিভার থেকে ডাকা হয়। এখন অ্যালার্মের মতো বাজে। */
    fun fired(context: Context, id: Int, text: String) {
        save(context, list(context).filterNot { it.id == id })
        ObakAlarm.fire(context, text)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra(ObakReminders.EXTRA_TEXT) ?: return
        val id = intent.getIntExtra(ObakReminders.EXTRA_ID, 0)
        ObakReminders.fired(context, id, text)
    }
}