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
import android.graphics.drawable.Icon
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
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.math.abs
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
 *
 * 除了摇一摇，还挂了另外三个快捷入口，浮层都是这里同一个：通知栏上的「速记」按钮、
 * 控制中心的磁贴、屏幕边缘的悬浮球。通知按钮要先经过 QuickNoteProxyActivity 那一帧透明页，
 * 好让通知栏收起来；磁贴直接开 QuickNoteActivity 全屏页，不经过这里；
 * 通知和悬浮球最后都走 ACTION_QUICK_NOTE 把浮层弹出来。
 *
 * 服务活着的条件：速记通知 / 摇一摇 / 悬浮球，三个里开着一个就活着，全关才收工。
 * 速记通知是主入口，和摇一摇没有关系：摇一摇关掉，通知照旧挂着。
 */
class ShakeService : Service(), SensorEventListener {

    private lateinit var sm: SensorManager
    private var wm: WindowManager? = null
    private var overlay: View? = null

    // 挂上传感器期间一直握着：vivo 这类 ROM 会在后台把进程连同传感器回调一起冻住，
    // 只有持一把 PARTIAL_WAKE_LOCK 才不容易被冻。服务收工 / 传感器解绑时释放
    private var wakeLock: PowerManager.WakeLock? = null

    // 屏幕边缘的速记球，开关在齿轮里，默认没有
    private var ball: View? = null
    private var ballWm: WindowManager? = null

    // 摇一摇自己的开关。速记通知 / 悬浮球单独开着时服务也会活着，但这时不能靠摇动弹窗
    private var shakeEnabled = false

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
            if (shakeEnabled && overlay == null && screenOn && now - lastEventAt > 15_000L) {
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
        shakeEnabled = ShakeConfig.enabled(this)
        tuning = ShakeConfig.tuning(this)
        dbg("service create sens=${ShakeConfig.sensitivity(this)} tuning=$tuning")
        postForegroundNotification()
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
        syncSensor()
        handler.postDelayed(watchdog, 30_000L)
        syncBall()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 开机自启 / 系统重启服务时 intent 是 null，这时要按设置决定还开不开。
        // 速记通知、摇一摇、悬浮球各是自己一条命，三个都关才收工
        shakeEnabled = ShakeConfig.enabled(this)
        val notifOn = ShakeConfig.notifEnabled(this)
        if (!notifOn && !shakeEnabled && !ShakeConfig.ballEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 齿轮里改了灵敏度 / 开关了悬浮球会再 start 一次，顺手把参数和球换掉
        tuning = ShakeConfig.tuning(this)
        // 从主界面进来时权限可能刚变过，刷新通知上的提示（开关变了也换一条）
        postForegroundNotification()
        syncSensor()
        syncBall()
        if (intent?.action == ACTION_QUICK_NOTE) openQuickNote()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        releaseSensor()
        runCatching { unregisterReceiver(screenReceiver) }
        dismissOverlay()
        removeBall()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire()
        }
        dbg("wakelock acquire")
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) runCatching { lock.release() }
            dbg("wakelock release")
        }
        wakeLock = null
    }

    /** 摇一摇关着就不该偷听传感器：监听和唤醒锁都按开关走，省电也少一项被系统盯上的理由 */
    private fun syncSensor() {
        if (!shakeEnabled) {
            releaseSensor()
            return
        }
        registerSensor()
    }

    private fun releaseSensor() {
        runCatching { sm.unregisterListener(this) }
        releaseWakeLock()
    }

    private fun registerSensor() {
        runCatching { sm.unregisterListener(this) }
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            dbg("register: no accelerometer")
            releaseWakeLock()
            return
        }
        // 只听普通加速度计：线性加速度各家实现差异大，一会儿灵一会儿不灵
        val ok = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, handler)
        dbg("register: ${sensor.name} ok=$ok")
        if (ok) {
            lastEventAt = SystemClock.elapsedRealtime()
            gravityReady = false
            resetSwing()
            acquireWakeLock()
        } else {
            releaseWakeLock()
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

        if (overlay != null || !screenOn || !shakeEnabled) return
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

    /**
     * 挂前台通知。速记通知开着时是那条带「速记」按钮的正经通知；
     * 关掉了但摇一摇 / 悬浮球还要服务活着时，退成一条最低优先级的「保持运行」，
     * 系统不显示图标、只在通知栏里躺着——前台服务本来就必须带一条通知。
     */
    private fun postForegroundNotification() {
        val full = ShakeConfig.notifEnabled(this)
        startForeground(if (full) NOTIF_ID else NOTIF_QUIET_ID, buildNotification(full))
        // 换了另一条就撤掉旧的，通知栏里不留两条
        runCatching {
            getSystemService(NotificationManager::class.java)
                .cancel(if (full) NOTIF_QUIET_ID else NOTIF_ID)
        }
    }

    private fun buildNotification(full: Boolean): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "速记通知", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_QUIET, "速记后台运行", NotificationManager.IMPORTANCE_MIN)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, if (full) CHANNEL else CHANNEL_QUIET)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)

        if (!full) {
            return builder
                .setContentTitle("砚台速记在后台")
                .setContentText("速记通知关着；这条只是让摇一摇 / 悬浮球的服务活着")
                .build()
        }

        // 通知上的「速记」：走那个一帧透明页，通知栏跟着收起来，浮层不会被面板压住
        val note = PendingIntent.getActivity(
            this, 1,
            Intent(this, QuickNoteProxyActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val lacking = !Settings.canDrawOverlays(this)
        return builder
            .setContentTitle("砚台 · 速记")
            .setContentText(
                if (lacking) "还差悬浮窗权限：砚台 → 我的 → 齿轮 → 悬浮窗「去开」"
                else "点下面的「速记」，在任何应用里写一句"
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_edit), "速记", note
                ).build()
            )
            .build()
    }

    /** 通知按钮、悬浮球共用这一个出口：没权限就明说，不做成点了没反应 */
    private fun openQuickNote() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this, "还差悬浮窗权限：砚台 → 我的 → 齿轮 → 悬浮窗「去开」", Toast.LENGTH_LONG
            ).show()
            return
        }
        showOverlay()
    }

    /** 照设置把小球放上 / 拿掉。开关一关就整个移除，屏幕上不留残影 */
    private fun syncBall() {
        val want = ShakeConfig.ballEnabled(this) && Settings.canDrawOverlays(this)
        when {
            want && ball == null -> addBall()
            !want && ball != null -> removeBall()
        }
    }

    private fun addBall() {
        val windowManager = getSystemService(WindowManager::class.java) ?: return
        ballWm = windowManager
        val size = dp(46)
        val metrics = resources.displayMetrics
        val saved = ShakeConfig.ballPos(this)
        var x = saved?.first ?: (metrics.widthPixels - size - dp(6))
        var y = saved?.second ?: (metrics.heightPixels * 0.6f).toInt()
        // 换过屏幕尺寸 / 方向时旧坐标可能出界，先拉回来
        x = x.coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
        y = y.coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))

        val view = TextView(this).apply {
            text = "记"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(0x2F, 0x4B, 0x9E))
                setStroke(dp(1), Color.argb(0x59, 0xFF, 0xFF, 0xFF))
            }
            elevation = dp(10).toFloat()
        }
        val params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        // 按位移阈值分「点一下」和「拖」，不然拖完松手会顺手弹窗
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var fromX = 0
        var fromY = 0
        var dragging = false
        view.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    fromX = params.x
                    fromY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        params.x = (fromX + dx).toInt()
                            .coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
                        params.y = (fromY + dy).toInt()
                            .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
                        runCatching { ballWm?.updateViewLayout(v, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        // 松手记住位置，下次还在原处
                        ShakeConfig.setBallPos(this, params.x, params.y)
                        dbg("ball moved to ${params.x},${params.y}")
                    } else {
                        openQuickNote()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) ShakeConfig.setBallPos(this, params.x, params.y)
                    true
                }
                else -> false
            }
        }

        ball = view
        if (runCatching { windowManager.addView(view, params) }.isFailure) {
            dbg("ball add failed")
            ball = null
            ballWm = null
            return
        }
        dbg("ball shown at $x,$y")
    }

    private fun removeBall() {
        ball?.let { view ->
            runCatching { ballWm?.removeView(view) }
            dbg("ball removed")
        }
        ball = null
        ballWm = null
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
                    // 和速记页写的是同一个文件、同一份内存；写完会通知主界面刷新
                    if (!Store.get(applicationContext).add(text, Tags.all.first())) return@setOnClickListener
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
        /** 速记通知关着、但服务还得活着时用的静默通道 */
        private const val CHANNEL_QUIET = "quick_note_quiet"
        private const val NOTIF_ID = 42
        private const val NOTIF_QUIET_ID = 43

        /** 快捷入口用的一条指令：服务收到就把浮层弹出来 */
        const val ACTION_QUICK_NOTE = "com.ren.yantai.action.QUICK_NOTE"
        private const val TICK_MS = 18L
        private const val TRIGGER_MS = 120L

        /** 常驻唤醒锁的名字：只看摇一摇这一条命，方便在电池统计里认出来 */
        private const val WAKE_LOCK_TAG = "Yantai:ShakeSensor"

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

        /** 通知按钮 / 悬浮球都走这条：叫起服务来弹同一个浮层 */
        fun quickNote(ctx: Context) {
            val intent = Intent(ctx, ShakeService::class.java).setAction(ACTION_QUICK_NOTE)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent)
            else ctx.startService(intent)
        }
    }
}
