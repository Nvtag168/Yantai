package com.ren.yantai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * 摇一摇速记（应用外）：前台服务在后台听传感器，
 * 明显晃动时弹出悬浮窗，写一句直接存进速记。
 * 需要悬浮窗权限（在「我的」齿轮里开关时申请）。
 */
class ShakeService : Service(), SensorEventListener {
    private lateinit var sm: SensorManager
    private var wm: WindowManager? = null
    private var overlay: View? = null
    private var lastShake = 0L
    // 数摇的次数：低通滤掉重力后，看主导方向的加速度正负反转，
    // 每反转一次算摇一下，1.6 秒内摇满三下触发
    private val gravity = FloatArray(3)
    private var lastSign = 0
    private var lastPeakAt = 0L
    private val peaks = ArrayDeque<Long>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIF_ID, buildNotification())
        sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val handler = Handler(Looper.getMainLooper())
        // 只听普通加速度计：线性加速度各家手机实现差异大，一会儿灵一会儿不灵
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, handler)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 砚台被划掉时把自己重新拉起来，摇一摇不跟着死
        runCatching { start(this) }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        sm.unregisterListener(this)
        removeOverlay()
        super.onDestroy()
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (overlay != null) return
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return
        // 低通估重力，剩下的就是手摇出来的加速度
        for (i in 0..2) gravity[i] = gravity[i] * 0.8f + e.values[i] * 0.2f
        val lin = FloatArray(3) { e.values[it] - gravity[it] }
        // 主导方向：三个轴里绝对值最大的那个
        val axis = (0..2).maxByOrNull { kotlin.math.abs(lin[it]) } ?: 0
        val v = lin[axis]
        val now = System.currentTimeMillis()
        if (kotlin.math.abs(v) > 3.0f) {
            val sign = if (v > 0) 1 else -1
            if (lastSign != 0 && sign != lastSign && now - lastPeakAt > 120) {
                lastPeakAt = now
                peaks.addLast(now)
                while (peaks.isNotEmpty() && now - peaks.first() > 1600) peaks.removeFirst()
                buzz(30)
                if (peaks.size >= 3 && now - lastShake > 2500) {
                    lastShake = now
                    peaks.clear()
                    buzz(120)
                    showOverlay()
                }
            }
            lastSign = sign
        }
    }

    private fun buzz(ms: Long) {
        runCatching {
            val vibrator = getSystemService(android.os.Vibrator::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator?.vibrate(
                    android.os.VibrationEffect.createOneShot(
                        ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION") vibrator?.vibrate(ms)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "摇一摇速记", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        return builder
            .setContentTitle("砚台 · 摇一摇速记开着")
            .setContentText("在任何应用里摇一摇，弹出速记悬浮窗")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        val windowManager = getSystemService(WindowManager::class.java)
        wm = windowManager

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.rgb(0xF5, 0xEE, 0xDB))
                setStroke(dp(1), Color.rgb(0xCE, 0xC0, 0xA0))
            }
            elevation = dp(12).toFloat()
        }
        card.addView(TextView(this).apply {
            text = "砚台 · 速记"
            textSize = 16f
            setTextColor(Color.rgb(0x1C, 0x19, 0x15))
            paint.isFakeBoldText = true
        })
        val input = EditText(this).apply {
            hint = "想到什么就写下来"
            textSize = 15f
            minLines = 2
            setTextColor(Color.rgb(0x1C, 0x19, 0x15))
            setHintTextColor(Color.rgb(0x8A, 0x82, 0x74))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.rgb(0xFD, 0xF9, 0xEE))
                setStroke(dp(1), Color.rgb(0xCE, 0xC0, 0xA0))
            }
            setPadding(dp(13), dp(11), dp(13), dp(11))
        }
        card.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = Button(this).apply {
            text = "取消"
            setOnClickListener { removeOverlay() }
        }
        val save = Button(this).apply {
            text = "存下"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.rgb(0x2F, 0x4B, 0x9E))
            }
            setOnClickListener {
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) {
                    Store(applicationContext).add(text, "灵感")
                    Toast.makeText(this@ShakeService, "存进砚台速记了", Toast.LENGTH_SHORT).show()
                }
                removeOverlay()
            }
        }
        row.addView(cancel, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(10) })
        row.addView(save, LinearLayout.LayoutParams(0, dp(48), 1f))
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.88f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.35f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }
        overlay = card
        // 权限在检查之后被收回等情况不能让服务崩掉
        if (runCatching { windowManager.addView(card, params) }.isFailure) {
            overlay = null
            return
        }
        input.requestFocus()
        val imm = getSystemService(InputMethodManager::class.java)
        input.postDelayed({ imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }, 150)
    }

    private fun removeOverlay() {
        // 关掉悬浮窗后 4 秒内不再触发，免得手还没停稳又弹出来
        lastShake = System.currentTimeMillis() + 1500
        peaks.clear()
        lastSign = 0
        // 写完一次后服务容易被系统回收/传感器停摆，主动把自己重新拉起来，
        // 不用等用户再进一次砚台才恢复
        runCatching { start(this) }
        overlay?.let { view ->
            runCatching { wm?.removeView(view) }
        }
        overlay = null
    }

    companion object {
        private const val CHANNEL = "shake_snip"
        private const val NOTIF_ID = 42

        fun start(ctx: Context) {
            val intent = Intent(ctx, ShakeService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent)
            else ctx.startService(intent)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, ShakeService::class.java))
        }
    }
}
