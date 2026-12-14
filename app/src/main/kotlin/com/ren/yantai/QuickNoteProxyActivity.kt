package com.ren.yantai

import android.app.Activity
import android.os.Bundle

/**
 * 磁贴专用的一帧透明页。
 *
 * 控制中心只有「启动一个界面」时才会自己收起来；直接在磁贴里弹浮层的话，
 * 面板盖在上面，速记窗只露出下半截。所以点磁贴先进这里：把浮层叫起来，自己马上退场，
 * 用户看不到这个页面，只看到面板收上去、速记窗浮出来。
 */
class QuickNoteProxyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShakeService.quickNote(this)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
