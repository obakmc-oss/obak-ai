package com.obak.ai.device

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Display
import java.io.ByteArrayOutputStream

/** স্ক্রিনের ছবি নেওয়ার সেবা। অনুমতি দিলে এই সেশনে চলে, বন্ধ করলে থামে। */
class ScreenCaptureService : Service() {

    companion object {
        private const val CHANNEL_ID = "obak_screen"
        private const val NOTIF_ID = 9101
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val MAX_WIDTH = 720

        /** সবচেয়ে সাম্প্রতিক স্ক্রিনের ছবি (JPEG)। */
        @Volatile
        var latestJpeg: ByteArray? = null

        /** ছবি নেওয়া চলছে কিনা। */
        @Volatile
        var running: Boolean = false

        fun start(context: Context, code: Int, data: Intent) {
            val i = Intent(context, ScreenCaptureService::class.java)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_DATA, data)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenCaptureService::class.java))
        }
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var worker: HandlerThread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val code = intent.getIntExtra(EXTRA_CODE, 0)
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()

        val mpm = getSystemService(MediaProjectionManager::class.java)
        val mp = mpm.getMediaProjection(code, data)
        projection = mp

        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                cleanup()
                stopSelf()
            }
        }, null)

        startCapture(mp)
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "OBAK স্ক্রিন", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("OBAK স্ক্রিন দেখছে")
            .setContentText("স্ক্রিন ছবি দেখার অনুমতি চালু আছে।")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun startCapture(mp: MediaProjection) {
        val dm = getSystemService(DisplayManager::class.java)
        val metrics = DisplayMetrics()
        dm.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)

        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val dpi = metrics.densityDpi

        val thread = HandlerThread("obak-shot").also { it.start() }
        worker = thread

        val ir = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        ir.setOnImageAvailableListener({ r -> onFrame(r) }, Handler(thread.looper))
        reader = ir

        virtualDisplay = mp.createVirtualDisplay(
            "OBAK",
            w,
            h,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            ir.surface,
            null,
            null
        )
        running = true
    }

    private fun onFrame(r: ImageReader) {
        val image: Image = r.acquireLatestImage() ?: return
        try {
            val plane = image.planes[0]
            val rowPadding = plane.rowStride - plane.pixelStride * image.width
            val full = Bitmap.createBitmap(
                image.width + rowPadding / plane.pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            full.copyPixelsFromBuffer(plane.buffer)
            val cropped = Bitmap.createBitmap(full, 0, 0, image.width, image.height)
            val scaled = scaleTo(cropped, MAX_WIDTH)

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
            latestJpeg = out.toByteArray()
        } catch (e: Exception) {
        } finally {
            image.close()
        }
    }

    private fun scaleTo(src: Bitmap, maxW: Int): Bitmap {
        if (src.width <= maxW) return src
        val h = (src.height * maxW.toFloat() / src.width).toInt()
        return Bitmap.createScaledBitmap(src, maxW, h, true)
    }

    private fun cleanup() {
        running = false
        latestJpeg = null

        try { virtualDisplay?.release() } catch (e: Exception) {}
        try { reader?.close() } catch (e: Exception) {}
        try { projection?.stop() } catch (e: Exception) {}

        virtualDisplay = null
        reader = null
        projection = null
    }

    override fun onDestroy() {
        cleanup()
        worker?.quitSafely()
        worker = null
        super.onDestroy()
    }
}