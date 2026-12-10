package com.zarar.zxcoverlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.zarar.zxcoverlay.action.STOP"
        private const val CHANNEL_ID = "zxc_overlay"
        private const val NOTIFICATION_ID = 1

        @Volatile
        var isRunning = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams

    private var bubbleView: View? = null
    private var panelView: View? = null

    /** On/off state of the 4 panel buttons. */
    private val buttonStates = BooleanArray(4)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        bubbleParams = newLayoutParams().apply { x = dp(16); y = dp(180) }
        panelParams = newLayoutParams().apply { x = dp(16); y = dp(180) }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Must be called quickly after startForegroundService().
        startInForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (bubbleView == null && panelView == null) showBubble()
        isRunning = true
        return START_STICKY
    }

    override fun onDestroy() {
        removeView(bubbleView)
        removeView(panelView)
        bubbleView = null
        panelView = null
        isRunning = false
        super.onDestroy()
    }

    // ---------------------------------------------------------------- Bubble

    private fun showBubble() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        attachDrag(handle = view, root = view, params = bubbleParams) { expandPanel() }
        windowManager.addView(view, bubbleParams)
        bubbleView = view
    }

    private fun expandPanel() {
        val bubble = bubbleView ?: return
        val screenW = resources.displayMetrics.widthPixels

        // Open the panel where the bubble currently is (kept fully on screen).
        panelParams.x = bubbleParams.x.coerceIn(0, (screenW - dp(240)).coerceAtLeast(0))
        panelParams.y = bubbleParams.y

        removeView(bubble)
        bubbleView = null
        showPanel()
    }

    // ----------------------------------------------------------------- Panel

    private fun showPanel() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_panel, null)

        // Header is the drag handle.
        attachDrag(handle = view.findViewById(R.id.panelHeader), root = view, params = panelParams)

        // Close button -> collapse back into the bubble.
        view.findViewById<View>(R.id.btnClose).setOnClickListener { collapsePanel() }

        // 4 toggle buttons.
        val tvCount = view.findViewById<TextView>(R.id.tvCount)
        val ids = intArrayOf(R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4)
        ids.forEachIndexed { index, id ->
            val button = view.findViewById<TextView>(id)
            button.isSelected = buttonStates[index]
            button.setOnClickListener {
                buttonStates[index] = !buttonStates[index]
                button.isSelected = buttonStates[index]
                tvCount.text = "${buttonStates.count { it }}/4"
                onButtonToggled(index, buttonStates[index])
            }
        }
        tvCount.text = "${buttonStates.count { it }}/4"

        windowManager.addView(view, panelParams)
        panelView = view
    }

    private fun collapsePanel() {
        val panel = panelView ?: return
        val screenW = resources.displayMetrics.widthPixels

        bubbleParams.x = panelParams.x.coerceIn(0, (screenW - dp(60)).coerceAtLeast(0))
        bubbleParams.y = panelParams.y

        removeView(panel)
        panelView = null
        showBubble()
    }

    /**
     * Called whenever one of the 4 panel buttons is toggled.
     * [index] is 0..3, [enabled] is the new state. Put your own logic here.
     */
    private fun onButtonToggled(index: Int, enabled: Boolean) {
        val label = getString(
            when (index) {
                0 -> R.string.btn_1
                1 -> R.string.btn_2
                2 -> R.string.btn_3
                else -> R.string.btn_4
            }
        )
        Toast.makeText(this, "$label: ${if (enabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------- Helpers

    /** Makes [root] draggable by touching [handle]. A touch without movement calls [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(
        handle: View,
        root: View,
        params: WindowManager.LayoutParams,
        onTap: (() -> Unit)? = null
    ) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        var dragging = false

        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downX = event.rawX
                    downY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        val dm = resources.displayMetrics
                        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - root.height).coerceAtLeast(0)
                        params.x = (startX + dx).coerceIn(0, maxX)
                        params.y = (startY + dy).coerceIn(0, maxY)
                        windowManager.updateViewLayout(root, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) onTap?.invoke()
                    true
                }
                else -> false
            }
        }
    }

    private fun newLayoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
    }

    private fun removeView(view: View?) {
        if (view == null) return
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
            // View was already removed.
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // --------------------------------------------------------- Notification

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun startInForeground() {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notif_stop), stop)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }
}
