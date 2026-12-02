package com.obak.ai.device

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * লাইভ ক্যামেরা: পেছনের ক্যামেরা চালু থাকে এবং সর্বশেষ ছবি তৈরি রাখে।
 * এই ছবিটাই স্ক্রিনে দেখানো হয় ("সহকারী যা দেখছে") এবং সহকারীকেও পাঠানো হয়।
 * তাই স্ক্রিনে যা দেখা যায়, সহকারী ঠিক সেটাই দেখে।
 */
object LiveCamera {

    private const val PREFS = "obak_live_camera"
    private const val KEY_AUTO = "auto_start"
    private const val WAIT_MS = 6000L
    private const val CONVERT_EVERY_MS = 500L
    private const val JPEG_QUALITY = 70

    private val _running = MutableStateFlow(false)

    /** ক্যামেরা চালু আছে কিনা। স্ক্রিন এটা দেখে বাটনের অবস্থা ও ছবির বক্স দেখায়। */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _preview = MutableStateFlow<ByteArray?>(null)

    /** সর্বশেষ ছবি (JPEG, সোজা করা)। স্ক্রিন ও সহকারী দুজনেই এটা ব্যবহার করে। */
    val preview: StateFlow<ByteArray?> = _preview.asStateFlow()

    private var lastConvert = 0L

    @Volatile private var orientation = 90
    @Volatile private var device: CameraDevice? = null
    @Volatile private var session: CameraCaptureSession? = null
    @Volatile private var reader: ImageReader? = null
    @Volatile private var thread: HandlerThread? = null

    fun hasPermission(context: Context): Boolean = CameraLook.hasPermission(context)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** হোম স্ক্রিনের বাটন থেকে ডাকা হয়। পরের ভয়েস সেশন শুরু হলে ক্যামেরা নিজে চালু হবে। */
    fun requestAutoStart(context: Context) {
        prefs(context).edit().putBoolean(KEY_AUTO, true).apply()
    }

    /** সেশন শুরুতে একবার জিজ্ঞেস করে। true হলে ক্যামেরা চালু করতে হবে, আর ফ্ল্যাগ মুছে যায়। */
    fun takeAutoStart(context: Context): Boolean {
        val p = prefs(context)
        val on = p.getBoolean(KEY_AUTO, false)
        if (on) p.edit().putBoolean(KEY_AUTO, false).apply()
        return on
    }

    /** ক্যামেরা চালু করে। সফল হলে null, না হলে ত্রুটির বার্তা। */
    @SuppressLint("MissingPermission")
    fun start(context: Context): String? {
        if (_running.value) return null
        if (!hasPermission(context)) return "ক্যামেরার অনুমতি নেই"

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = backCameraId(manager) ?: return "পেছনের ক্যামেরা পাওয়া যায়নি"

        orientation = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

        val ht = HandlerThread("obak-live-camera")
        ht.start()
        thread = ht
        val handler = Handler(ht.looper)

        try {
            val size = pickSize(manager, id)
            val rd = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            rd.setOnImageAvailableListener({ r -> onFrame(r) }, handler)
            reader = rd

            val opened = CountDownLatch(1)
            val camHolder = arrayOfNulls<CameraDevice>(1)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(cam: CameraDevice) {
                    camHolder[0] = cam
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
                cleanup()
                return "ক্যামেরা খুলতে দেরি হচ্ছে"
            }
            val cam = camHolder[0] ?: run {
                cleanup()
                return "ক্যামেরা খোলা যায়নি"
            }
            device = cam

            val configured = CountDownLatch(1)
            val sessHolder = arrayOfNulls<CameraCaptureSession>(1)
            cam.createCaptureSession(
                listOf(rd.surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        sessHolder[0] = s
                        configured.countDown()
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        configured.countDown()
                    }
                },
                handler
            )

            if (!configured.await(WAIT_MS, TimeUnit.MILLISECONDS)) {
                cleanup()
                return "ক্যামেরা প্রস্তুত হচ্ছে না"
            }
            val s = sessHolder[0] ?: run {
                cleanup()
                return "ক্যামেরার সেশন চালু হয়নি"
            }
            session = s

            val request = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(rd.surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }

            s.setRepeatingRequest(request.build(), null, handler)
            _running.value = true
            return null
        } catch (e: Exception) {
            cleanup()
            return "ক্যামেরায় সমস্যা: " + e.javaClass.simpleName
        }
    }

    /** ক্যামেরা বন্ধ করে। বারবার ডাকলেও সমস্যা নেই। */
    fun stop() {
        cleanup()
    }

    /** সর্বশেষ ছবি। ক্যামেরা চালু না থাকলে বা ছবি তৈরি না হলে null। */
    fun jpegFrame(): ByteArray? = _preview.value

    private fun onFrame(r: ImageReader) {
        val image = r.acquireLatestImage() ?: return
        try {
            val now = System.currentTimeMillis()
            // সেকেন্ডের ভগ্নাংশে একবার ছবি বানানো হয়, যাতে ফোন ধীর না হয়
            if (now - lastConvert < CONVERT_EVERY_MS) return
            lastConvert = now

            val nv = toNv21(image)
            _preview.value = toJpeg(nv, image.width, image.height)
        } catch (e: Exception) {
        } finally {
            image.close()
        }
    }

    /** NV21 থেকে সোজা করা JPEG বানায়। */
    private fun toJpeg(nv: ByteArray, w: Int, h: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        YuvImage(nv, ImageFormat.NV21, w, h, null)
            .compressToJpeg(Rect(0, 0, w, h), JPEG_QUALITY, out)

        val bytes = out.toByteArray()
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

        val matrix = Matrix().apply { postRotate(orientation.toFloat()) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)

        val o2 = ByteArrayOutputStream()
        rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, o2)
        return o2.toByteArray()
    }

    /** YUV_420_888 থেকে NV21 বানায়। সব প্লেনের stride ঠিকভাবে ধরা হয়। */
    private fun toNv21(image: Image): ByteArray {
        val w = image.width
        val h = image.height
        val out = ByteArray(w * h + w * h / 2)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val yRow = yPlane.rowStride
        val yPix = yPlane.pixelStride

        var pos = 0
        for (row in 0 until h) {
            for (col in 0 until w) {
                out[pos++] = yBuf.get(row * yRow + col * yPix)
            }
        }

        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val uRow = uPlane.rowStride
        val uPix = uPlane.pixelStride
        val vRow = vPlane.rowStride
        val vPix = vPlane.pixelStride

        for (row in 0 until h / 2) {
            for (col in 0 until w / 2) {
                out[pos++] = vBuf.get(row * vRow + col * vPix)
                out[pos++] = uBuf.get(row * uRow + col * uPix)
            }
        }

        return out
    }

    private fun cleanup() {
        _running.value = false

        try {
            session?.close()
        } catch (e: Exception) {
        }
        session = null

        try {
            device?.close()
        } catch (e: Exception) {
        }
        device = null

        try {
            reader?.close()
        } catch (e: Exception) {
        }
        reader = null

        thread?.quitSafely()
        thread = null

        _preview.value = null
    }

    private fun backCameraId(manager: CameraManager): String? {
        return manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }

    /** প্রায় 720p-এর মধ্যে সবচেয়ে বড় মাপ, যাতে লাইভ রূপান্তর হালকা থাকে। */
    private fun pickSize(manager: CameraManager, id: String): Size {
        val map = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888)?.toList().orEmpty()

        return sizes.filter { it.width * it.height <= 1280 * 720 }
            .maxByOrNull { it.width * it.height }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: Size(640, 480)
    }
}