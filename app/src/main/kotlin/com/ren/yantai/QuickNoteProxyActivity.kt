package com.ren.yantai

import android.app.Activity
import android.os.Bundle

/**
 * 通知栏「速记」按钮专用的一帧透明页。
 *
 * 通知栏不收起来，浮层就被面板压住一半；而这台 ROM 只有真的去启动一个界面时才肯收面板，
 * 所以点通知按钮先进这里：把浮层叫起来，自己马上退场，
 * 用户看不到这个页面，只看到通知栏收上去、速记窗浮出来。
 *
 * 磁贴不走这里：它直接开 [QuickNoteActivity] 全屏页，跟面板收不收没关系。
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
