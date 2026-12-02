package com.obak.ai.brain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import com.obak.ai.device.ObakScreenReader

/**
 * টাইমার সেট হয় ফোনের ঘড়িতে।
 * বন্ধ বা বাতিলও হয় সেখান থেকে, OBAK স্ক্রিন সেবা দিয়ে।
 */
object ObakTimer {

    private const val OLD_TIMER_ID = 9001
    private const val SHOW_TIMERS_ACTION = "android.intent.action.SHOW_TIMERS"

    /**
     * ঘড়ির টাইমার স্ক্রিনে নিচে বাঁদিকের ■ বোতামের আশেপাশে একের পর এক চেষ্টার অবস্থান (স্ক্রিনের অনুপাতে)।
     * প্রতিটা চেষ্টার পর দেখা হয় টাইমার থেমেছে কিনা।
     */
    private val TAP_POINTS = listOf(
        Pair(0.35f, 0.84f),
        Pair(0.35f, 0.82f),
        Pair(0.36f, 0.86f)
    )

    private val START_WORDS = listOf("Start", "শুরু")
    private val STOP_WORDS = listOf("Stop", "বন্ধ করুন", "Dismiss")
    private val CANCEL_WORDS = listOf("Reset", "Cancel", "Delete", "রিসেট", "বাতিল", "মুছুন")

    /** টাইমার চললে বা বাজলে স্ক্রিনে থাকে এমন লেখা। থেমে গেলে এগুলো থাকে না। */
    private val TIMER_RUNNING_WORDS = listOf("OBAK টাইমার", "Total", "Keep screen on")

    private val main = Handler(Looper.getMainLooper())

    /** ফোনের ঘড়িতে টাইমার চালু করে। ফর্ম খোলা থাকলে নিজে শুরু চাপে। */
    fun start(context: Context, minutes: Int): String {
        if (minutes <= 0) return "টাইমারের সময় পাওয়া যায়নি।"

        cancelOldOwnTimer(context)

        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "OBAK টাইমার")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)

        if (!startClockIntent(context, intent)) {
            return "ফোনের ঘড়ি অ্যাপ খোলা যায়নি, টাইমার চালু হয়নি।"
        }

        main.postDelayed({ ObakScreenReader.clickInClock(START_WORDS, false) }, 2000L)
        return minutes.toString() + " মিনিটের টাইমার চালু করা হলো।"
    }

    /**
     * টাইমার বন্ধ বা বাতিল।
     * ঘড়ির টাইমার স্ক্রিন খোলা থাকলে এখনই থামায়। না থাকলে ঘড়ি খুলে থামায়।
     */
    fun stop(context: Context): String {
        cancelOldOwnTimer(context)

        if (!ObakScreenReader.isConnected()) {
            return "টাইমার বন্ধ করতে সেটিংস থেকে 'OBAK স্ক্রিন' চালু করুন।"
        }

        if (ObakScreenReader.screenHas(TIMER_RUNNING_WORDS)) {
            attempt(context, 0)
            return "টাইমার বন্ধ করছি।"
        }

        if (!startClockIntent(context, Intent(SHOW_TIMERS_ACTION))) {
            return "ফোনের ঘড়ি খোলা যায়নি, টাইমার বন্ধ হয়নি।"
        }

        main.postDelayed({ attempt(context, 0) }, 1500L)
        return "ঘড়ির টাইমার খুলে বন্ধ করছি।"
    }

    /**
     * index 0: লেখা বা আইকন দিয়ে চেষ্টা।
     * index 1 বা তার বেশি: TAP_POINTS-এর একটা জায়গায় টোকা।
     * প্রতিটা চেষ্টার পর ১.২ সেকেন্ড পরে দেখা হয় টাইমার থেমেছে কিনা। না থামলে পরের চেষ্টা।
     */
    private fun attempt(context: Context, index: Int) {
        if (index > TAP_POINTS.size) {
            obakToast(context, "OBAK: টাইমার বন্ধ হলো না। স্ক্রিন: " + ObakScreenReader.screenSummary())
            return
        }

        ObakScreenReader.resetTapNote()

        val acted = if (index == 0) {
            ObakScreenReader.clickInClock(STOP_WORDS, false) ||
                    ObakScreenReader.clickInClock(CANCEL_WORDS, false) ||
                    ObakScreenReader.clickIconIfScreenHas(TIMER_RUNNING_WORDS, false, false)
        } else {
            val p = TAP_POINTS[index - 1]
            ObakScreenReader.tapAt(p.first, p.second)
        }

        if (!acted) {
            if (index == 0) {
                attempt(context, 1)
            } else {
                obakToast(context, "OBAK: টোকা দেওয়া যায়নি। " + ObakScreenReader.lastTapNote())
            }
            return
        }

        main.postDelayed({
            if (!ObakScreenReader.screenHas(TIMER_RUNNING_WORDS)) {
                obakToast(context, "OBAK: টাইমার বন্ধ হলো")
            } else {
                attempt(context, index + 1)
            }
        }, 1200L)
    }

    /** আগের সংস্করণের OBAK-নিজস্ব টাইমার থাকলে সেটা বাতিল করে। */
    private fun cancelOldOwnTimer(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            OLD_TIMER_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}