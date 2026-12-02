package com.obak.ai.brain

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class OrbState { READY, LISTENING, SPEAKING }

/**
 * সব অ্যাপের উপরে ভাসমান একটা গোল বাবল।
 * মাঝখানে OBAK লেখা থাকে। কথা বললে ভেতরে কণা ঝিলমিল করে।
 * টেনে সরানো যায়, একবার চাপলে onTap চলে (কথোপকথন বন্ধ হবে)।
 */
class OrbOverlay(private val context: Context, private val onTap: () -> Unit) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var orbView: OrbView? = null
    private var params: WindowManager.LayoutParams? = null

    private var startRawX = 0f
    private var startRawY = 0f
    private var startX = 0
    private var startY = 0
    private var moved = false

    fun show() {
        if (orbView != null) return
        val density = context.resources.displayMetrics.density
        val size = (78 * density).toInt()
        val type = if (Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lp = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.END
        lp.x = (12 * density).toInt()
        lp.y = (220 * density).toInt()

        val view = OrbView(context)
        view.setOnTouchListener { v, e -> handleTouch(v, e) }
        wm.addView(view, lp)
        orbView = view
        params = lp
    }

    fun setState(state: OrbState) {
        main.post { orbView?.setState(state) }
    }

    fun hide() {
        val view = orbView ?: return
        orbView = null
        params = null
        main.post {
            view.stopAnimation()
            try {
                wm.removeView(view)
            } catch (e: Exception) {
            }
        }
    }

    private fun handleTouch(v: View, e: MotionEvent): Boolean {
        val p = params ?: return false
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                startRawX = e.rawX
                startRawY = e.rawY
                startX = p.x
                startY = p.y
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - startRawX
                val dy = e.rawY - startRawY
                if (abs(dx) > 12 || abs(dy) > 12) moved = true
                p.x = startX - dx.toInt()
                p.y = startY + dy.toInt()
                wm.updateViewLayout(v, p)
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) onTap()
                return true
            }
        }
        return false
    }

    private class Particle(
        var angle: Float,
        var dist: Float,
        var speed: Float,
        var size: Float,
        var alpha: Int
    )

    private class OrbView(ctx: Context) : View(ctx) {
        private var state = OrbState.READY
        private var phase = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val rnd = Random(7)
        private val particles = List(46) {
            Particle(
                angle = rnd.nextFloat() * 6.2831f,
                dist = rnd.nextFloat(),
                speed = 0.4f + rnd.nextFloat() * 0.8f,
                size = 0.8f + rnd.nextFloat() * 1.6f,
                alpha = 120 + rnd.nextInt(135)
            )
        }

        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
        }

        init {
            animator.start()
        }

        fun setState(s: OrbState) {
            state = s
            invalidate()
        }

        fun stopAnimation() {
            animator.cancel()
        }

        private fun colorFor(): Int = when (state) {
            OrbState.READY -> 0xFF22D3EE.toInt()
            OrbState.LISTENING -> 0xFF4ADE80.toInt()
            OrbState.SPEAKING -> 0xFF60A5FA.toInt()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val base = minOf(width, height) / 2f * 0.78f
            val wobble = if (state == OrbState.READY) {
                0f
            } else {
                (sin(phase * 2 * Math.PI) * base * 0.05).toFloat()
            }
            val r = base + wobble
            val color = colorFor()

            // বাইরের আভা
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = color
            paint.alpha = 60
            canvas.drawCircle(cx, cy, r * 1.18f, paint)

            // মূল গোলক (কাঁচের মতো স্বচ্ছ)
            paint.alpha = 255
            paint.shader = RadialGradient(
                cx - r * 0.3f, cy - r * 0.3f, r * 1.4f,
                intArrayOf(0x66FFFFFF, 0x33FFFFFF.toInt(), 0x110B1520),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, paint)
            paint.shader = null

            // কণা: শুধু কথা বললে বা শুনলে ঝিলমিল করে
            if (state != OrbState.READY) {
                val active = if (state == OrbState.SPEAKING) 1f else 0.6f
                for (p in particles) {
                    val a = p.angle + phase * 6.2831f * p.speed
                    val d = r * (0.2f + 0.75f * p.dist) * (0.92f + 0.08f * sin(phase * 6.2831f + p.angle * 3f))
                    val px = cx + cos(a) * d
                    val py = cy + sin(a) * d
                    paint.color = color
                    paint.alpha = (p.alpha * active).toInt()
                    canvas.drawCircle(px, py, p.size * (width / 120f), paint)
                }
            }

            // মাঝখানে OBAK লেখা
            textPaint.textSize = r * 0.42f
            val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("OBAK", cx, textY, textPaint)
        }
    }
}