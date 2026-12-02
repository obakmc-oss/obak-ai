package com.obak.ai.device

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** স্ক্রিন ছবির অনুমতি চাওয়ার ছোট পর্দা। অনুমতি দিলে সেবা চালু হয়ে পর্দা বন্ধ হয়। */
class ScreenCaptureActivity : ComponentActivity() {

    private val askPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data: Intent? = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCaptureService.start(this, result.resultCode, data)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mpm = getSystemService(MediaProjectionManager::class.java)
        askPermission.launch(mpm.createScreenCaptureIntent())
    }
}