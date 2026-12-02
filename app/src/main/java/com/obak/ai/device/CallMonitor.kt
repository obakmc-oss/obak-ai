package com.obak.ai.device

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.obak.ai.brain.ObakLiveService

object CallMonitor {

    const val STATE_RINGING = "ringing"
    const val STATE_ENDED = "ended"

    /** নম্বর দিয়ে Contacts এ নাম খোঁজে। না মিললে null। */
    fun nameFor(context: Context, number: String): String? {
        if (number.isBlank()) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    /** আসা কল ধরে। সফল হলে true। */
    fun accept(context: Context): Boolean {
        if (!hasAnswerPermission(context)) return false
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false
            tm.acceptRingingCall()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** চলমান বা আসা কল কেটে দেয়। সফল হলে true। */
    fun end(context: Context): Boolean {
        if (!hasAnswerPermission(context)) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false
            tm.endCall()
        } catch (e: Exception) {
            false
        }
    }

    private fun hasAnswerPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED
    }
}

/** ফোনের কল অবস্থা শোনে। সহকারী চালু থাকলেই খবর পাঠায়। */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""
                val name = CallMonitor.nameFor(context, number)
                val caller = name ?: if (number.isBlank()) "অজানা নম্বর" else "অচেনা নম্বর"
                ObakLiveService.sendCallEvent(context, CallMonitor.STATE_RINGING, caller)
            }
            TelephonyManager.EXTRA_STATE_IDLE,
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                ObakLiveService.sendCallEvent(context, CallMonitor.STATE_ENDED, "")
            }
        }
    }
}