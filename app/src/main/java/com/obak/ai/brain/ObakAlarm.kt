package com.obak.ai.brain

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.obak.ai.device.ObakScreenReader

/**
 * অ্যালার্ম সেট হয় ফোনের নিজের ঘড়ি অ্যাপে।
 * সেভ (সবুজ ✓) ও বন্ধ বা বাতিলও হয় সেখান থেকে, OBAK স্ক্রিন সেবা দিয়ে।
 * fire() শুধু OBAK-এর রিমাইন্ডারের জন্য।
 */
object ObakAlarm {

    const val EXTRA_LABEL = "label"

    private const val NOTIFY_ID = 9002
    private const val CHANNEL_ID = "obak_alarm"
    private const val RING_MS = 120_000L
    private const val OBAK_LABEL = "OBAK"

    private val DISMISS_WORDS = listOf("Dismiss", "বন্ধ করুন", "Stop")
    private val SHADE_WORDS = listOf("Dismiss", "বন্ধ করুন")
    private val SAVE_WORDS = listOf("Save", "সংরক্ষণ", "সেভ")

    /** অ্যালার্ম এডিট ফর্মে থাকে এমন লেখা। ফর্ম খোলা থাকলেই ✓ চাপা হয়। */
    private val ALARM_FORM_WORDS = listOf(
        "Repeat", "Label", "Ringtone", "Vibrate",
        "পুনরাবৃত্তি", "লেবেল", "রিংটোন", "ভাইব্রেট"
    )

    private val main = Handler(Looper.getMainLooper())

    /** ফোনের ঘড়িতে অ্যালার্ম সেট করে। ফর্ম খুললে সবুজ ✓ নিজে চাপে। */
    fun set(context: Context, hour: Int, minute: Int, label: String): String {
        cancelOldOwnAlarm(context)

        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { OBAK_LABEL })
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)

        if (!startClockIntent(context, intent)) {
            return "ফোনের ঘড়ি অ্যাপ খোলা যায়নি, অ্যালার্ম সেট হয়নি।"
        }

        main.postDelayed({
            ObakScreenReader.clickInClock(SAVE_WORDS, false) ||
                    ObakScreenReader.clickIconIfScreenHas(ALARM_FORM_WORDS, true, true)
        }, 2500L)

        val time = String.format("%02d:%02d", hour, minute)
        return "অ্যালার্ম সেট করা হলো, সময় " + time + "।"
    }

    /**
     * অ্যালার্ম বন্ধ বা বাতিল।
     * এখন বাজলে বোতাম চাপে। না বাজলে ঘড়ির তালিকায় OBAK-এর চালু অ্যালার্মের সুইচ বন্ধ করে।
     */
    fun stop(context: Context): String {
        cancelOldOwnAlarm(context)
        NotificationManagerCompat.from(context).cancel(NOTIFY_ID)

        if (ObakScreenReader.clickInClock(DISMISS_WORDS, false) ||
            ObakScreenReader.clickInClock(SHADE_WORDS, true)
        ) {
            return "অ্যালার্ম বন্ধ করা হলো।"
        }

        if (!ObakScreenReader.isConnected()) {
            return "অ্যালার্ম বন্ধ করতে সেটিংস থেকে 'OBAK স্ক্রিন' চালু করুন।"
        }

        if (!startClockIntent(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))) {
            return "ফোনের ঘড়ি খোলা যায়নি।"
        }

        main.postDelayed({
            val n = ObakScreenReader.turnOffOwnAlarms(OBAK_LABEL)
            obakToast(
                context,
                when {
                    n > 0 -> "OBAK: " + n + "টি অ্যালার্ম বাতিল হলো"
                    n == 0 -> "OBAK: বাতিল করার মতো চালু OBAK অ্যালার্ম নেই"
                    else -> "OBAK: স্ক্রিন সেবা চালু নেই"
                }
            )
        }, 1500L)

        return "ঘড়ির অ্যালার্ম বাতিল করছি।"
    }

    /** OBAK-এর রিমাইন্ডার বাজায়। নোটিফিকেশনের শব্দ ২ মিনিট পর নিজে থেকে থামে। */
    fun fire(context: Context, label: String) {
        ensureChannel(context)
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("OBAK রিমাইন্ডার")
            .setContentText(label)
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setTimeoutAfter(RING_MS)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFY_ID, n)
        } catch (e: SecurityException) {
        }
    }

    /** আগের সংস্করণের OBAK-নিজস্ব অ্যালার্ম থাকলে সেটা বাতিল করে। */
    private fun cancelOldOwnAlarm(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context))
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val ch = NotificationChannel(
            CHANNEL_ID,
            "OBAK রিমাইন্ডার",
            NotificationManager.IMPORTANCE_HIGH
        )
        ch.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        ch.enableVibration(true)
        nm.createNotificationChannel(ch)
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            NOTIFY_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** ফোনের ঘড়ি খোলার ইন্টেন্ট। খুলতে পারলে true। */
internal fun startClockIntent(context: Context, intent: Intent): Boolean {
    return try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}

/** স্ক্রিনের নিচে ছোট বার্তা দেখায়। যেকোনো থ্রেড থেকে ডাকা যায়। */
internal fun obakToast(context: Context, msg: String) {
    Handler(Looper.getMainLooper()).post {
        Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
    }
}

/** আগের সংস্করণের পেন্ডিং অ্যালার্মের জন্য। ম্যানিফেস্টে এই রিসিভার আগের মতোই থাকবে। */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(ObakAlarm.EXTRA_LABEL) ?: "অ্যালার্ম"
        ObakAlarm.fire(context, label)
    }
}