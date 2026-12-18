package com.sfj3861.gddualapp

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * On-screen BPM pill. Intentionally independent from the video compositor:
 * it is a local system overlay and is not included in screen recording by
 * the app's camera/stream composition pipeline.
 */
class PulseOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var pill: TextView? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            text = "-- BPM"
            textSize = 20f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(22, 14, 22, 14)
            setBackgroundColor(android.graphics.Color.argb(220, 25, 30, 40))
            elevation = 12f
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 28
            y = 180
        }
        windowManager.addView(view, params)
        pill = view
        val prefs = getSharedPreferences("pulse_overlay", Context.MODE_PRIVATE)
        val savedX = prefs.getInt("x", 28)
        val savedY = prefs.getInt("y", 180)
        params.x = savedX
        params.y = savedY
        windowManager.updateViewLayout(view, params)
        view.setOnTouchListener(object : android.view.View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0
            override fun onTouch(v: android.view.View, event: android.view.MotionEvent): Boolean {
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY
                        startX = params.x; startY = params.y
                        return true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (event.rawX - downX).toInt()
                        params.y = startY + (event.rawY - downY).toInt()
                        windowManager.updateViewLayout(view, params)
                        return true
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val bpm = intent.getIntExtra(EXTRA_BPM, 0)
                pill?.text = if (bpm > 0) "$bpm BPM" else "-- BPM"
            }
            ACTION_STOP -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        pill?.let { if (::windowManager.isInitialized) windowManager.removeView(it) }
        pill = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_UPDATE = "com.sfj3861.gddualapp.PULSE_UPDATE"
        const val ACTION_STOP = "com.sfj3861.gddualapp.PULSE_STOP"
        const val EXTRA_BPM = "bpm"
        fun update(context: Context, bpm: Int) {
            context.startService(Intent(context, PulseOverlayService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_BPM, bpm)
            })
        }
        fun stop(context: Context) {
            context.startService(Intent(context, PulseOverlayService::class.java).apply { action = ACTION_STOP })
        }
    }
}
