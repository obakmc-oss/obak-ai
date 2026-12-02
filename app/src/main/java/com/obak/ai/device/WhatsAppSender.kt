package com.obak.ai.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object WhatsAppSender {

    /** নাম দিয়ে Contacts থেকে নম্বর খোঁজে। না পেলে null। */
    fun findNumberByName(context: Context, name: String): String? {
        if (name.isBlank()) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%" + name.trim() + "%"),
                null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    /** বাংলাদেশি নম্বর (01xxxxxxxxx) কে WhatsApp এর আন্তর্জাতিক ফরম্যাটে আনে। */
    fun toWaNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("880") -> digits
            digits.startsWith("0") -> "880" + digits.substring(1)
            else -> digits
        }
    }

    /** WhatsApp চ্যাট খুলে বার্তা আগে থেকে লেখা রাখে। পাঠানোর বোতাম ব্যবহারকারী চাপবেন। */
    fun prepare(context: Context, name: String, message: String): String {
        val number = findNumberByName(context, name)
            ?: return "\"" + name + "\" নামে কন্টাক্টে নম্বর পাওয়া যায়নি।"
        val wa = toWaNumber(number)
        if (wa.length < 8) return "নম্বরটি ঠিক নেই।"

        val uri = Uri.parse("https://wa.me/" + wa + "?text=" + Uri.encode(message))
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            name + " এর জন্য WhatsApp খোলা হয়েছে। বার্তা লেখা আছে, পাঠাতে বোতাম চাপুন।"
        } catch (e: Exception) {
            "WhatsApp খুলতে সমস্যা হয়েছে।"
        }
    }
}