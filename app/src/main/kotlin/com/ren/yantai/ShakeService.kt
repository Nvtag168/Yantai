package com.ren.yantai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.math.sqrt

/**
 * 摇一摇速记（应用外）。
 *
 * 前台服务常驻听加速度计，判定成立就在最上层弹一个速记浮层，
 * 写完直接存进原来的 Store（和速记页同一份 snips.json）。
 * 服务不依赖主界面：开机自启（BootReceiver）、被系统收掉后 START_STICKY 自己回来、
 * 传感器被静默停掉时 watchdog 会重新挂上监听。
 *
 * 判定按「来回摆动」而不按峰值大小：减掉重力后，单次冲高只算一次单向甩动；
 * 相邻两次甩动方向相反且间隔落在摇动频率区间里，才记一次来回；
 * 连续来回够 [ShakeTuning.minSwings] 次才触发。拿起、放下、走路一步都只有单向，凑不出来。
 *
 * 判定参数集中在 ShakeConfig.tuning()。
 */
class ShakeService : Service(), SensorEventListener {

    private lateinit var sm: SensorManager
    private var wm: WindowManager? = null
    private var overlay: View? = null

    // 真正的值在 onCreate 里读：属性初始化时 Context 还没挂上
    private var tuning = ShakeTuning(
        ampFloor = 4.5f, minSwings = 3,
        minFreqHz = 0.8f, maxFreqHz = 3.5f,
        windowMs = 2500L, cooldownMs = 3200L
    )

    // 低通估出来的重力，剩下的就是手摇出来的加速度
    private val gravity = FloatArray(3)
    private var gravityReady = false

    // 当前这次单向甩动的峰值、发生时刻、以及峰值那一刻的方向
    private var lobePeakMag = 0f
    private var lobePeakRaw = 0f
    private var lobePeakAt = 0L
    private val lobePeakDir = FloatArray(3)
    // true = 可以开始记下一次甩动；冲高回落并落回低水位后才放开，
    // 不然一次甩动的衰减尾巴会被再数一遍
    private var lobeArmed = true

    // 上一次甩动的方向与时刻，用来判断这次是不是「反过来了」
    private val lastDir = FloatArray(3)
    private var lastDirAt = 0L
    // 已计入的来回时刻，窗口外的会被丢掉
    private val swings = ArrayDeque<Long>()
    private var nextArmedAt = 0L

    private var lastEventAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    // 调试心跳：3 秒一行，看清传感器数据有没有进来、有没有被冻住
    private var hbSamples = 0
    private var hbLogAt = 0L
    private var hbPeak = 0f
    private var hbMaxGap = 0L

    // 这台 vivo 会成段吞掉第三方 App 的 logcat，所以同一条调试信息另存一份文件，用 run-as 取
    private lateinit var debugLog: File

    // 息屏不响应。用广播跟着亮灭屏走，不在每帧传感器里查电源状态
    private var screenOn = true
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    dbg("screen on")
                }
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    dbg("screen off")
                }
            }
        }
    }

    /** 有的系统在后台待一会儿会把传感器静默停掉：屏幕亮着却长时间没数据就重挂一次 */
    private val watchdog = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (overlay == null && screenOn && now - lastEventAt > 15_000L) {
                dbg("watchdog: no sensor data for ${now - lastEventAt}ms, re-register")
                registerSensor()
            }
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        debugLog = File(filesDir, "shake-debug.log")
        tuning = ShakeConfig.tuning(this)
        dbg("service create sens=${ShakeConfig.sensitivity(this)} tuning=$tuning")
        startForeground(NOTIF_ID, buildNotification())
        sm = getSystemService(SensorManager::class.java)
        screenOn = getSystemService(PowerManager::class.java)?.isInteractive == true
        dbg("service create screenOn=$screenOn overlayOk=${Settings.canDrawOverlays(this)}")
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
        }
        registerSensor()
        handler.postDelayed(watchdog, 30_000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 开机自启 / 系统重启服务时 intent 是 null，这时要按设置决定还开不开
        if (!ShakeConfig.enabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 齿轮里改了灵敏度会再 start 一次，顺手把参数换掉
        tuning = ShakeConfig.tuning(this)
        // 从主界面进来时权限可能刚变过，刷新通知上的提示
        if (intent != null) {
            runCatching {
                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        sm.unregisterListener(this)
        runCatching { unregisterReceiver(screenReceiver) }
        dismissOverlay()
        super.onDestroy()
    }

    private fun registerSensor() {
        runCatching { sm.unregisterListener(this) }
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            dbg("register: no accelerometer")
            return
        }
        // 只听普通加速度计：线性加速度各家实现差异大，一会儿灵一会儿不灵
        val ok = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, handler)
        dbg("register: ${sensor.name} ok=$ok")
        if (ok) {
            lastEventAt = SystemClock.elapsedRealtime()
            gravityReady = false
            resetSwing()
        }
    }

    private fun resetSwing() {
        lobePeakMag = 0f
        lobePeakRaw = 0f
        lobeArmed = true
        lastDirAt = 0L
        swings.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val now = SystemClock.elapsedRealtime()
        val gap = now - lastEventAt
        if (gap > hbMaxGap) hbMaxGap = gap
        lastEventAt = now
        hbSamples++

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        if (!gravityReady) {
            // 头一帧重力还没估出来，直接拿它当基准，不然 9.8 会被当成一次猛摇
            gravity[0] = x
            gravity[1] = y
            gravity[2] = z
            gravityReady = true
            dbg("gravity init")
            return
        }
        gravity[0] = gravity[0] * GRAVITY_ALPHA + x * (1f - GRAVITY_ALPHA)
        gravity[1] = gravity[1] * GRAVITY_ALPHA + y * (1f - GRAVITY_ALPHA)
        gravity[2] = gravity[2] * GRAVITY_ALPHA + z * (1f - GRAVITY_ALPHA)
        val lx = x - gravity[0]
        val ly = y - gravity[1]
        val lz = z - gravity[2]
        val mag = sqrt(lx * lx + ly * ly + lz * lz)
        if (mag > hbPeak) hbPeak = mag

        // 心跳放在所有挡板前面：先证明数据进得来，再谈判定
        if (now - hbLogAt >= HB_MS) {
            dbg(
                "hb n=$hbSamples maxGap=${hbMaxGap}ms peak=${fmt(hbPeak)} " +
                    "screenOn=$screenOn overlay=${overlay != null} armed=$lobeArmed " +
                    "floor=${fmt(tuning.ampFloor)}"
            )
            hbLogAt = now
            hbSamples = 0
            hbPeak = 0f
            hbMaxGap = 0L
        }

        if (overlay != null || !screenOn) return
        if (now < nextArmedAt) return

        if (!lobeArmed) {
            // 上一次甩动的余波还没落下去，这段时间不记新的。
            // 释放阈值跟着上一次的峰值走：猛摇时采样点可能都在半空，固定的低水位永远等不到
            val release = maxOf(tuning.ampFloor * LOBE_RELEASE, lobePeakMag * LOBE_REARM)
            if (mag < release) {
                lobeArmed = true
                lobePeakMag = 0f
            }
            return
        }
        if (mag > lobePeakMag) {
            lobePeakMag = mag
            lobePeakRaw = sqrt(x * x + y * y + z * z)
            lobePeakAt = now
            lobePeakDir[0] = lx
            lobePeakDir[1] = ly
            lobePeakDir[2] = lz
        }
        // 冲到幅度下限、又回落掉四成，这一下甩动就算结束了
        if (lobePeakMag >= tuning.ampFloor && mag < lobePeakMag * LOBE_DECAY) {
            judgeSwing(lobePeakAt, lobePeakDir, lobePeakMag, lobePeakRaw)
            // lobePeakMag 留着，下一轮用它算释放水位
            lobeArmed = false
        }
    }

    /**
     * 一次单向甩动结束：方向与上一次相反、且间隔落在摇动频率区间里，才记一次来回。
     * 同向的、太慢的（拿起手机）、太快的（抖动）都不计入，顺手把链条断开。
     */
    private fun judgeSwing(at: Long, dir: FloatArray, peakMag: Float, rawMag: Float) {
        val len = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        if (len < 0.001f) return
        val ux = dir[0] / len
        val uy = dir[1] / len
        val uz = dir[2] / len

        var counted = false
        var reject = ""
        var dot = 0f
        var dtMs = 0L
        if (lastDirAt > 0L) {
            dot = ux * lastDir[0] + uy * lastDir[1] + uz * lastDir[2]
            dtMs = at - lastDirAt
            if (dot >= DIR_OPPOSITE) {
                reject = "same-dir"
            } else if (dtMs < tuning.minHalfPeriodMs) {
                // 太快：抖动噪声，不算一次来回
                swings.clear()
                reject = "too-fast"
            } else if (dtMs > tuning.maxHalfPeriodMs) {
                // 太慢：拿起手机、翻手腕这类慢动作，链条断了
                swings.clear()
                reject = "too-slow"
            } else {
                swings.addLast(at)
                while (swings.isNotEmpty() && at - swings.first() > tuning.windowMs) {
                    swings.removeFirst()
                }
                counted = true
            }
        }

        val freq = freqHz()
        val triggered = counted && swings.size >= tuning.minSwings
        val verdict = when {
            triggered -> "TRIGGER"
            counted -> "count"
            reject == "same-dir" -> "skip(same-dir)"
            reject == "too-fast" -> "skip(too-fast)"
            reject == "too-slow" -> "skip(too-slow)"
            else -> "first"
        }
        // 每次判定（每个峰值）只打一行，不逐帧刷屏
        dbg(
            "raw=${fmt(rawMag)} linPeak=${fmt(peakMag)} swings=${swings.size} " +
                "freq=${fmt(freq)}Hz dot=${fmt(dot)} dt=${dtMs}ms " +
                "dir=${fmt(ux)},${fmt(uy)},${fmt(uz)} $verdict"
        )

        lastDir[0] = ux
        lastDir[1] = uy
        lastDir[2] = uz
        lastDirAt = at

        if (!counted) return
        if (!triggered) {
            buzz(TICK_MS)
            return
        }
        swings.clear()
        lobePeakMag = 0f
        lobeArmed = false
        nextArmedAt = at + tuning.cooldownMs
        buzz(TRIGGER_MS)
        showOverlay()
    }

    /** 用窗口内相邻来回的平均间隔估频率：来回一次占半个周期，f = 500 / 平均间隔(ms) */
    private fun freqHz(): Float {
        if (swings.size < 2) return 0f
        val span = (swings.last() - swings.first()).toFloat()
        if (span <= 0f) return 0f
        return 500f * (swings.size - 1) / span
    }

    private fun fmt(v: Float): String = "%.1f".format(v)

    /**
     * 调试日志：logcat 和文件各写一份。
     * 这台 ROM 会成段吞掉第三方 App 的 logcat（同一份代码时有时无），文件才是可靠通道：
     * adb shell run-as com.ren.yantai cat files/shake-debug.log
     */
    private fun dbg(msg: String) {
        Log.i(TAG, msg)
        runCatching {
            if (debugLog.length() > DEBUG_LOG_MAX) debugLog.delete()
            debugLog.appendText("${SystemClock.elapsedRealtime()} $msg\n")
        }
    }

    private fun buzz(ms: Long) {
        runCatching {
            val vibrator = getSystemService(android.os.Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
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
        val lacking = !Settings.canDrawOverlays(this)
        return builder
            .setContentTitle("砚台 · 摇一摇速记开着")
            .setContentText(
                if (lacking) "还差悬浮窗权限：砚台 → 我的 → 齿轮 → 悬浮窗「去开」"
                else "在任何应用里摇一摇，弹出速记窗"
            )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** 悬浮窗里按返回键（键盘弹着时走 onKeyPreIme）先关浮层 */
    private inner class OverlayCard(ctx: Context) : LinearLayout(ctx) {
        override fun onKeyPreIme(keyCode: Int, event: KeyEvent?): Boolean {
            if (keyCode == KeyEvent.KEYCODE_BACK && event?.action == KeyEvent.ACTION_UP) {
                dismissOverlay()
                return true
            }
            return super.onKeyPreIme(keyCode, event)
        }
    }

    private fun showOverlay() {
        if (overlay != null) return
        if (!Settings.canDrawOverlays(this)) return
        val windowManager = getSystemService(WindowManager::class.java)
        wm = windowManager

        val card = OverlayCard(this).apply {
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
        card.addView(TextView(this).apply {
            text = "摇出来的，写一句就存下"
            textSize = 11f
            setTextColor(Color.rgb(0x8A, 0x82, 0x74))
        })
        val input = EditText(this).apply {
            hint = "想到什么就写下来"
            textSize = 15f
            minLines = 2
            maxLines = 5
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
            setOnClickListener { dismissOverlay() }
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
                    // 和速记页写的是同一个文件，不另起一套数据
                    Store(applicationContext).add(text, Tags.all.first())
                    Toast.makeText(this@ShakeService, "存进砚台速记了", Toast.LENGTH_SHORT).show()
                }
                dismissOverlay()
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
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.35f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        // 点浮层外面也关掉，免得浮层盖在别的 App 上挡路
        card.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                dismissOverlay()
                true
            } else {
                false
            }
        }
        overlay = card
        // 权限在检查之后被收回、或别的浮层占着，不能让服务崩掉
        if (runCatching { windowManager.addView(card, params) }.isFailure) {
            dbg("overlay add failed")
            overlay = null
            return
        }
        dbg("overlay shown")
        input.requestFocus()
        val imm = getSystemService(InputMethodManager::class.java)
        input.postDelayed({ imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }, 150)
    }

    private fun dismissOverlay() {
        if (overlay != null) dbg("overlay dismissed")
        overlay?.let { view -> runCatching { wm?.removeView(view) } }
        overlay = null
        // 关掉以后冷却一轮，免得手还没停稳又弹出来
        resetSwing()
        lobeArmed = false
        nextArmedAt = SystemClock.elapsedRealtime() + tuning.cooldownMs
    }

    companion object {
        private const val CHANNEL = "shake_snip"
        private const val NOTIF_ID = 42
        private const val TICK_MS = 18L
        private const val TRIGGER_MS = 120L

        /**
         * 调试日志固定 tag，方便 adb logcat -s 过滤。
         * 用 Log.i 而不是 Log.d：vivo 这批 ROM 会把第三方 App 的 D/V 级日志丢掉（实测只有一条漏网）。
         */
        private const val TAG = "ShakeDetect"
        /** 心跳日志间隔，毫秒 */
        private const val HB_MS = 3000L
        /** 调试文件上限，超过就清空重来 */
        private const val DEBUG_LOG_MAX = 256L * 1024L

        /** 重力低通系数：越靠近 1 越不会把慢速晃动吃进重力，能保住 1.5~2 Hz 的来回 */
        private const val GRAVITY_ALPHA = 0.9f
        /** 从峰值回落多少算这次甩动结束：掉到 35% 才算真过了零位，防止余波被拆成好几下 */
        private const val LOBE_DECAY = 0.35f
        /** 回落这个比例以下才放开记下一次，防止衰减尾巴被重复计数 */
        private const val LOBE_RELEASE = 0.4f
        /** 释放水位也跟着上一次峰值走：猛摇时很难回到固定低水位 */
        private const val LOBE_REARM = 0.5f
        /** 方向点积小于它才算「反过来了」：0.3 = 差不多转过去 70° 以上 */
        private const val DIR_OPPOSITE = 0.3f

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
