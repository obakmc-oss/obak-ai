package com.obak.ai.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * পেছনের ক্যামেরা দিয়ে একটা ছবি তোলে। কোনো UI লাগে না, তাই ভয়েসে কথা বলার সময়ও কাজ করে।
 * ছবি ছোট করে JPEG হিসেবে ফেরত দেয়, যাতে সহকারী সেটা দেখে পড়তে পারে।
 */
object CameraLook {

    class Shot(val jpeg: ByteArray?, val note: String)

    private const val MAX_SIDE = 720
    private const val WAIT_MS = 6000L
    private const val FOCUS_SETTLE_MS = 700L

    fun hasPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun capture(context: Context): Shot {
        if (!hasPermission(context)) return Shot(null, "ক্যামেরার অনুমতি নেই")

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = backCameraId(manager) ?: return Shot(null, "পেছনের ক্যামেরা পাওয়া যায়নি")

        val thread = HandlerThread("obak-camera")
        thread.start()
        val handler = Handler(thread.looper)

        var device: CameraDevice? = null
        var session: CameraCaptureSession? = null
        var reader: ImageReader? = null
        var jpeg: ByteArray? = null
        var note = "ছবি তোলা যায়নি"

        try {
            val size = pickSize(manager, camId)
            val imageReader = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 1)
            reader = imageReader

            val photo = CountDownLatch(1)
            imageReader.setOnImageAvailableListener({ r ->
                val image = r.acquireLatestImage()
                if (image != null) {
                    try {
                        val buf = image.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        jpeg = shrink(bytes)
                        note = "ঠিক আছে"
                    } catch (e: Exception) {
                        note = "ছবি পড়তে সমস্যা"
                    } finally {
                        image.close()
                    }
                }
                photo.countDown()
            }, handler)

            val opened = CountDownLatch(1)
            manager.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(cam: CameraDevice) {
                    device = cam
                    opened.countDown()
                }

                override fun onDisconnected(cam: CameraDevice) {
                    cam.close()
                    opened.countDown()
                }

                override fun onError(cam: CameraDevice, error: Int) {
                    cam.close()
                    opened.countDown()
                }
            }, handler)

            if (!opened.await(WAIT_MS, TimeUnit.MILLISECONDS)) {
                return Shot(null, "ক্যামেরা খুলতে দেরি হচ্ছে")
            }
            val cam = device ?: return Shot(null, "ক্যামেরা খোলা যায়নি")

            val configured = CountDownLatch(1)
            val sessionHolder = arrayOfNulls<CameraCaptureSession>(1)
            cam.createCaptureSession(
                listOf(imageReader.surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        sessionHolder[0] = s
                        configured.countDown()
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        configured.countDown()
                    }
                },
                handler
            )

            if (!configured.await(WAIT_MS, TimeUnit.MILLISECONDS)) {
                return Shot(null, "ক্যামেরা প্রস্তুত হচ্ছে না")
            }
            val s = sessionHolder[0] ?: return Shot(null, "ক্যামেরার সেশন চালু হয়নি")
            session = s

            // আলো ও ফোকাস মেলার জন্য একটু সময়
            Thread.sleep(FOCUS_SETTLE_MS)

            val chars = manager.getCameraCharacteristics(camId)
            val orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

            val request = cam.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(imageReader.surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                set(CaptureRequest.JPEG_ORIENTATION, orientation)
            }

            s.capture(request.build(), null, handler)

            if (!photo.await(WAIT_MS, TimeUnit.MILLISECONDS)) {
                return Shot(null, "ছবি আসতে দেরি হচ্ছে")
            }

            val result = jpeg
            return if (result != null) Shot(result, note) else Shot(null, note)
        } catch (e: Exception) {
            return Shot(null, "ক্যামেরায় সমস্যা: " + e.javaClass.simpleName)
        } finally {
            try {
                session?.close()
            } catch (e: Exception) {
            }
            try {
                device?.close()
            } catch (e: Exception) {
            }
            try {
                reader?.close()
            } catch (e: Exception) {
            }
            thread.quitSafely()
        }
    }

    private fun backCameraId(manager: CameraManager): String? {
        return manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }

    /** প্রায় 1080p-এর মধ্যে সবচেয়ে বড় ছবির মাপ বেছে নেয়। */
    private fun pickSize(manager: CameraManager, id: String): Size {
        val map = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()

        return sizes.filter { it.width * it.height <= 1920 * 1080 }
            .maxByOrNull { it.width * it.height }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: Size(1280, 720)
    }

    /** ছবি ছোট করে, যাতে পাঠাতে ও বুঝতে সহজ হয়। */
    private fun shrink(bytes: ByteArray): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        val scale = MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height)

        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt(),
                (bmp.height * scale).toInt(),
                true
            )
        } else {
            bmp
        }

        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 75, out)
        return out.toByteArray()
    }
}