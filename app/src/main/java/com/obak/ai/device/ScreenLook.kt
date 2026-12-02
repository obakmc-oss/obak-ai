package com.obak.ai.device

import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** স্ক্রিনের ছবি ও লেখা নেয়, আর শেষ বর্ণনা মনে রাখে। ছবি পাঠানো LiveSession করে। */
object ScreenLook {

    private const val PREFS = "obak_screen"
    private const val KEY_LAST = "last_description"

    /** ছবি (থাকলে), স্ক্রিনের লেখা, আর ছবি না থাকলে কারণ। */
    class Shot(val jpeg: ByteArray?, val text: String, val note: String)

    /** এখনকার স্ক্রিনের ছবি ও লেখা। অ্যান্ড্রয়েড ১১ বা তার উপরে আলাদা অনুমতি লাগে না। */
    fun capture(context: Context): Shot {
        sleepQuietly(120)

        val text = try {
            ObakScreenReader.readCurrentScreen()
        } catch (e: Exception) {
            ""
        }

        var jpeg = captureViaAccessibility()

        // প্রথমবার না হলে একবার আবার চেষ্টা
        if (jpeg == null) {
            sleepQuietly(500)
            jpeg = captureViaAccessibility()
        }

        if (jpeg == null) jpeg = ScreenCaptureService.latestJpeg

        if (jpeg == null) {
            // ফোন অ্যান্ড্রয়েড ১০ বা তার নিচে হলে একবার অনুমতির জানালা খোলা ছাড়া উপায় নেই
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !ScreenCaptureService.running) {
                openPermissionWindow(context)
                return Shot(null, text, "এই পুরোনো ফোনে ছবির জন্য একবার অনুমতি লাগে")
            }
            val reason = ObakScreenReader.lastShotError.ifEmpty { "ছবি নেওয়া যায়নি" }
            return Shot(null, text, reason)
        }

        return Shot(jpeg, text, "")
    }

    /** শেষ বর্ণনা মনে রাখে, যাতে পরে "আগের স্ক্রিনে কী ছিল" বললে শোনানো যায়। */
    fun remember(context: Context, text: String) {
        try {
            prefs(context).edit().putString(KEY_LAST, text).apply()
        } catch (e: Exception) {
        }
    }

    /** আগে দেখা স্ক্রিনের বর্ণনা। */
    fun last(context: Context): String {
        return try {
            prefs(context).getString(KEY_LAST, null)
                ?: "এখনো কোনো স্ক্রিনের বর্ণনা রাখা হয়নি।"
        } catch (e: Exception) {
            "আগের স্ক্রিনের বর্ণনা পড়া যায়নি।"
        }
    }

    /** অ্যাক্সেসিবিলিটি দিয়ে ছবি নেয়। ৫ সেকেন্ডের মধ্যে না এলে null। */
    private fun captureViaAccessibility(): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val latch = CountDownLatch(1)
        val result = AtomicReference<ByteArray?>(null)

        ObakScreenReader.captureJpeg { bytes ->
            result.set(bytes)
            latch.countDown()
        }

        latch.await(5, TimeUnit.SECONDS)
        return result.get()
    }

    fun openPermissionWindow(context: Context) {
        try {
            context.startActivity(
                Intent(context, ScreenCaptureActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun sleepQuietly(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
        }
    }
}