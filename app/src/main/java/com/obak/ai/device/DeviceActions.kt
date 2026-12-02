package com.obak.ai.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock

object DeviceActions {

    /** নির্দিষ্ট ঘণ্টা ও মিনিটে অ্যালার্ম সেট করে। ঘড়ি অ্যাপ খুলে দেখাবে। */
    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launch(context, intent, "অ্যালার্ম খোলা হয়েছে: " + twoDigit(hour) + ":" + twoDigit(minute))
    }

    /** নির্দিষ্ট সেকেন্ডের টাইমার সেট করে। ঘড়ি অ্যাপ খুলে দেখাবে। */
    fun setTimer(context: Context, seconds: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launch(context, intent, "টাইমার খোলা হয়েছে: " + formatSeconds(seconds))
    }

    /** গান বা ভিডিও খুঁজে চালায় (YouTube Data API দিয়ে প্রথম ফলাফল)। */
    fun openYouTubeSearch(context: Context, query: String): String {
        return YouTubePlayer.play(context, query)
    }

    /**
     * অ্যাপের নাম দিয়ে ফোনের ইনস্টল করা অ্যাপ খোঁজে ও খোলে।
     * নাম মেলাতে ছোট হাতের অক্ষর আর কিছু পরিচিত নাম ব্যবহার করে।
     */
    fun openApp(context: Context, appName: String): String {
        val pm = context.packageManager
        val wanted = normalize(appName)

        val launchables = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            0
        )

        var target: String? = null
        for (info in launchables) {
            val label = normalize(info.loadLabel(pm).toString())
            if (label == wanted || label.contains(wanted)) {
                target = info.activityInfo.packageName
                break
            }
        }

        if (target == null) {
            return "\"" + appName + "\" নামে অ্যাপ ফোনে পাওয়া যায়নি।"
        }

        val launch = pm.getLaunchIntentForPackage(target)
        if (launch == null) {
            return "অ্যাপটি খোলা যাচ্ছে না।"
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launch)
            "অ্যাপ খোলা হয়েছে: " + appName
        } catch (e: PackageManager.NameNotFoundException) {
            "অ্যাপটি খুঁজে পাওয়া যায়নি।"
        } catch (e: Exception) {
            "অ্যাপ খুলতে সমস্যা হয়েছে: " + (e.message ?: "অজানা")
        }
    }

    private fun normalize(s: String): String {
        return s.trim().lowercase().replace(" ", "")
    }

    private fun launch(context: Context, intent: Intent, okMessage: String): String {
        return try {
            context.startActivity(intent)
            okMessage
        } catch (e: Exception) {
            "অ্যাপ খুলতে সমস্যা হয়েছে: " + (e.message ?: "অজানা")
        }
    }

    private fun twoDigit(n: Int): String {
        return if (n < 10) "0" + n else n.toString()
    }

    private fun formatSeconds(total: Int): String {
        val m = total / 60
        val s = total % 60
        return if (s == 0) m.toString() + " মিনিট" else m.toString() + " মিনিট " + s + " সেকেন্ড"
    }
}