package com.allan.picnote

import com.au.module_androidui.ui.AbsNav2Activity
import android.os.Bundle
import android.content.res.Configuration

class MainActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleLog("on_create", " restored=${savedInstanceState != null}")
        window.isNavigationBarContrastEnforced = false
    }

    override fun onStart() { super.onStart(); lifecycleLog("on_start") }
    override fun onResume() { super.onResume(); lifecycleLog("on_resume") }
    override fun onPause() { lifecycleLog("on_pause"); super.onPause() }
    override fun onStop() { lifecycleLog("on_stop"); super.onStop() }
    override fun onDestroy() { lifecycleLog("on_destroy", " changingConfigurations=$isChangingConfigurations"); super.onDestroy() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        lifecycleLog("window_focus", " hasFocus=$hasFocus")
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        lifecycleLog("top_resumed", " topResumed=$isTopResumedActivity")
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        lifecycleLog("multi_window", " multiWindow=$isInMultiWindowMode")
    }

    private fun lifecycleLog(event: String, details: String = "") {
        val app = application as PicNoteApplication
        logd("event=activity_$event startupId=${app.startupId} pid=${app.processId} foregroundOrdinal=${app.foregroundOrdinal} activityId=${System.identityHashCode(this)} multiWindow=$isInMultiWindowMode windowFocus=${hasWindowFocus()}$details")
    }
}
