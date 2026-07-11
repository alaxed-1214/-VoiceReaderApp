package com.voicereader.helper.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.voicereader.helper.MainActivity
import com.voicereader.helper.R
import com.voicereader.helper.VoiceHelperApp
import com.voicereader.helper.accessibility.VoiceAccessibilityService

class FloatingButtonService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false

    companion object {
        private const val TAG = "FloatingButton"
        const val ACTION_START = "com.voicereader.helper.START_FLOATING"
        const val ACTION_STOP = "com.voicereader.helper.STOP_FLOATING"

        @Volatile
        var isRunning = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startFloating()
            ACTION_STOP -> stopFloating()
            else -> {}
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopFloating()
        super.onDestroy()
    }

    private fun startFloating() {
        if (floatingView != null) return

        try {
            startForeground(VoiceHelperApp.NOTIFICATION_ID, createNotification())
        } catch (e: Exception) {
            Log.e(TAG, "前台服务启动失败", e)
            stopSelf()
            return
        }

        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_button, null)

        floatingView?.setOnTouchListener { _, event ->
            onTouchEvent(event)
            true
        }

        floatingView?.setOnLongClickListener {
            openSettings()
            true
        }

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            dpToPx(80), dpToPx(80), layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = dpToPx(200)
        }

        try {
            windowManager.addView(floatingView, params)
            isRunning = true
        } catch (e: Exception) {
            Log.e(TAG, "显示悬浮球失败", e)
            isRunning = false
        }
    }

    private fun stopFloating() {
        try { floatingView?.let { windowManager.removeView(it) } } catch (e: Exception) {}
        floatingView = null
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun onTouchEvent(event: MotionEvent) {
        params?.let { p ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isDragging = false
                    initialX = p.x; initialY = p.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) isDragging = true
                    p.x = initialX + dx; p.y = initialY + dy
                    try { windowManager.updateViewLayout(floatingView, p) } catch (e: Exception) {}
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        readCurrentScreen()
                    } else {
                        snapToEdge(p)
                    }
                }
                else -> {}
            }
        }
    }

    private fun readCurrentScreen() {
        val service = VoiceAccessibilityService.instance
        if (service != null) {
            floatingView?.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            if (service.isCurrentlyReading()) {
                service.stopReading()
            } else {
                service.readScreenContent()
            }
        }
    }

    private fun openSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun snapToEdge(p: WindowManager.LayoutParams) {
        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        p.x = if (p.x < screenWidth / 2) 0 else screenWidth - dpToPx(80)
        p.y = p.y.coerceIn(0, displayMetrics.heightPixels - dpToPx(80))
        try { windowManager.updateViewLayout(floatingView, p) } catch (e: Exception) {}
    }

    private fun createNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, VoiceHelperApp.NOTIFICATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.service_running))
            .setContentText(getString(R.string.click_to_read))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
