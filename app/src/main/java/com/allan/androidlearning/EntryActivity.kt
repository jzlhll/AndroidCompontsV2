package com.allan.androidlearning

import android.content.pm.ActivityInfo
import com.au.module_androidui.ui.AbsNav2Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.allan.androidlearning.crashtest.debugEntryActivityCreateCrash
import com.allan.androidlearning.crashtest.debugEntryActivityPostMainThreadCrash
import com.au.module_android.Globals
import com.au.module_androidui.toast.MyToastUtil
import kotlinx.coroutines.delay

class EntryActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        navController.addOnDestinationChangedListener { _, page, _ ->
            requestedOrientation = when (page.id) {
                R.id.entryHomeFragment -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        debugEntryActivityCreateCrash()
        debugEntryActivityPostMainThreadCrash()
        EntryHelper(AnotherData(), this).test()
        if (savedInstanceState == null) openRequestedPage(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequestedPage(intent)
    }

    private fun openRequestedPage(intent: Intent) {
        val id = when (intent.getStringExtra("goto")) {
            "LiveData" -> R.id.liveDataFragment
            "FontTest" -> R.id.fontTestFragment
            else -> return
        }
        navController.navigate(id)
    }
}

object NetworkHelperToastMgr {
    private var toastRun:Runnable = Runnable {
        val isSuc = mTargetSuccess!! //到了这里必定已经设置过值了
        if (mStableIsSuccess != isSuc) {
            if (isSuc) {
                MyToastUtil.toastOnBottom("wifi suc!")
            } else {
                MyToastUtil.toastOnTopError("wifi fail!")
            }
            Log.d("allan", "发生变化")
        } else {
            Log.d("allan", "变来变去没有发生变化 都是$isSuc 不做toast")
        }
        mStableIsSuccess = isSuc
        Log.d("allan", "最后：最新的Stable $isSuc")
    }

    //我们将要成为的样子，到了delay时间以后，想要的状态
    private var mTargetSuccess:Boolean? = null

    //一段时间内的状态。比如：一直是true，中间闪断false，很快true，则该变量不会发生变化。
    private var mStableIsSuccess:Boolean? = null

    fun toastSuccess() {
        mTargetSuccess = true
        Log.d("allan", "delay to toast Target true")
        Globals.mainHandler.removeCallbacks(toastRun)
        Globals.mainHandler.postDelayed(toastRun, 3000)
    }

    fun toastConnectionLost() {
        val lastTarget = mTargetSuccess
        mTargetSuccess = false
        if (lastTarget != null) {
            Log.d("allan", "delay to toast Target false")
            mTargetSuccess = false //不得随意调整位置
            Globals.mainHandler.removeCallbacks(toastRun)
            Globals.mainHandler.postDelayed(toastRun, 3000)
        } else {
            Log.d("allan", "delay to toast Target false no toast")
        }
    }
}
