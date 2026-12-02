package com.obak.ai.brain

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.obak.ai.MainActivity
import com.obak.ai.device.CallMonitor
import com.obak.ai.persona.PersonaStyle

class ObakLiveService : Service() {

    companion object {
        const val ACTION_STOP = "com.obak.ai.action.STOP"
        const val ACTION_CALL = "com.obak.ai.action.CALL"
        const val EXTRA_KEY = "key"
        const val EXTRA_MODEL = "model"
        const val EXTRA_PERSONA = "persona"
        const val EXTRA_CALL_STATE = "call_state"
        const val EXTRA_CALLER = "caller"

        private const val CHANNEL_ID = "obak_live"
        private const val NOTIF_ID = 42

        @Volatile
        var running = false
            private set

        @Volatile
        var uiListener: LiveSessionListener? = null

        /** কল এলে বা শেষ হলে সার্ভিসকে জানায়। সার্ভিস না চললে কিছু করে না। */
        fun sendCallEvent(context: Context, state: String, caller: String) {
            if (!running) return
            val i = Intent(context, ObakLiveService::class.java)
                .setAction(ACTION_CALL)
                .putExtra(EXTRA_CALL_STATE, state)
                .putExtra(EXTRA_CALLER, caller)
            context.startService(i)
        }
    }

    private var session: LiveSession? = null
    private var orb: OrbOverlay? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var stopping = false

    private val relay = object : LiveSessionListener {
        override fun onLog(line: String) {
            uiListener?.onLog(line)
        }

        override fun onReady() {
            orb?.setState(OrbState.READY)
            session?.startAuto()
            uiListener?.onReady()
        }

        override fun onSpeaking(speaking: Boolean) {
            orb?.setState(if (speaking) OrbState.SPEAKING else OrbState.LISTENING)
            uiListener?.onSpeaking(speaking)
        }

        override fun onListening(listening: Boolean) {
            if (listening) orb?.setState(OrbState.LISTENING)
            uiListener?.onListening(listening)
        }

        override fun onClosed() {
            uiListener?.onClosed()
            stopEverything()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CALL) {
            if (running) {
                val state = intent.getStringExtra(EXTRA_CALL_STATE) ?: ""
                val caller = intent.getStringExtra(EXTRA_CALLER) ?: ""
                if (state == CallMonitor.STATE_RINGING) {
                    session?.onIncomingCall(caller)
                } else {
                    session?.onCallEnded()
                }
            }
            return START_NOT_STICKY
        }

        if (intent == null || intent.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY

        val key = intent.getStringExtra(EXTRA_KEY)
        if (key.isNullOrBlank()) {
            stopEverything()
            return START_NOT_STICKY
        }
        val model = intent.getStringExtra(EXTRA_MODEL) ?: ""
        val persona = try {
            PersonaStyle.valueOf(intent.getStringExtra(EXTRA_PERSONA) ?: "")
        } catch (e: Exception) {
            PersonaStyle.GIRLFRIEND
        }

        stopping = false
        running = true
        startForegroundCompat()
        acquireWakeLock()

        if (Settings.canDrawOverlays(this)) {
            val bubble = OrbOverlay(this) { stopEverything() }
            bubble.show()
            orb = bubble
        }

        val s = LiveSession(key, model, persona, applicationContext, relay)
        session = s
        s.connect()
        return START_NOT_STICKY
    }

    private fun stopEverything() {
        if (stopping) return
        stopping = true

        val s = session
        session = null
        s?.disconnect()

        orb?.hide()
        orb = null
        releaseWakeLock()

        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "OBAK কথোপকথন", NotificationManager.IMPORTANCE_LOW)
        )

        val openPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, ObakLiveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OBAK চালু আছে")
            .setContentText("কথা বলুন। বন্ধ করতে চাপুন।")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openPi)
            .addAction(0, "বন্ধ করুন", stopPi)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OBAK:live").apply { acquire() }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
    }
}