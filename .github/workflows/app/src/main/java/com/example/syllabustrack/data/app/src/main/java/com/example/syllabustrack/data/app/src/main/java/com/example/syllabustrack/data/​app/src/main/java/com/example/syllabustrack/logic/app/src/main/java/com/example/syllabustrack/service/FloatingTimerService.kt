package com.example.syllabustrack.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.syllabustrack.data.SubjectEntity
import com.example.syllabustrack.data.SyllabusDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FloatingTimerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var bubbleView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var subjectId: Long = -1L
    private var subjectName: String = "Study"
    private var elapsedSeconds: Long = 0L
    private var isRunning: Boolean = true

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (isRunning) {
                elapsedSeconds += 1L
                updateBubbleText()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        showBubble()
        handler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                saveElapsedTime()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                isRunning = !isRunning
                updateBubbleText()
                return START_STICKY
            }
        }
        subjectId = intent?.getLongExtra(EXTRA_SUBJECT_ID, -1L) ?: subjectId
        subjectName = intent?.getStringExtra(EXTRA_SUBJECT_NAME) ?: subjectName
        updateBubbleText()
        return START_STICKY
    }

    private fun showBubble() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 48f
            setColor(Color.parseColor("#111827"))
            setStroke(3, Color.parseColor("#38BDF8"))
        }

        val tv = TextView(this).apply {
            background = bg
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(28, 18, 28, 18)
            text = "00:00"
        }

        val typeFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            typeFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 260
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        tv.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(tv, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isRunning = !isRunning
                        updateBubbleText()
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = tv
        layoutParams = params
        windowManager?.addView(tv, params)
    }

    private fun updateBubbleText() {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        val state = if (isRunning) "" else " (II)"
        val shortName = subjectName.take(8)
        bubbleView?.text = "$shortName ${"%02d:%02d".format(mins, secs)}$state"
    }

    private fun saveElapsedTime() {
        if (subjectId <= 0L || elapsedSeconds <= 0L) return
        val secondsToAdd = elapsedSeconds
        val idToUpdate = subjectId
        serviceScope.launch {
            val dao = SyllabusDatabase.get(applicationContext).dao()
            // Simple direct update via observing is skipped in service; add a DAO query if needed.
            val subject: SubjectEntity? = null
            subject?.let {
                dao.updateSubject(it.copy(totalStudySeconds = it.totalStudySeconds + secondsToAdd))
            }
        }
    }

    private fun buildNotification(): Notification {
        val channelId = "floating_timer_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Floating Study Timer",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("SyllabusTrack Timer Running")
            .setContentText("Tap bubble to pause/resume. Open app to stop.")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        bubbleView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: View.OnAttachStateChangeListener) {
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 404
        const val EXTRA_SUBJECT_ID = "extra_subject_id"
        const val EXTRA_SUBJECT_NAME = "extra_subject_name"
        const val ACTION_TOGGLE = "action_toggle"
        const val ACTION_STOP = "action_stop"
    }
}
