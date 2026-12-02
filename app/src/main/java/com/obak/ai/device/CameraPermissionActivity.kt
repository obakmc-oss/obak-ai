package com.obak.ai.device

import android.Manifest
import android.app.Activity
import android.os.Bundle

/** ক্যামেরার অনুমতি চায়। একবার অনুমতি দিলে এটা আর দেখানো হয় না, তারপর নিজে বন্ধ হয়। */
class CameraPermissionActivity : Activity() {

    private val requestCode = 4312

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (CameraLook.hasPermission(this)) {
            finish()
            return
        }

        requestPermissions(arrayOf(Manifest.permission.CAMERA), requestCode)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finish()
    }
}