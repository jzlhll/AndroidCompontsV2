package com.au.module_android

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.annotation.MainThread
import androidx.lifecycle.ProcessLifecycleOwner
import com.au.module_android.crash.UncaughtExceptionHandlerObj
import com.au.module_android.init.GlobalBackgroundCallback
import com.au.module_android.init.optimizeSpTask
import com.au.module_android.log.LogTag
import com.au.module_android.screenadapter.ToutiaoScreenAdapter
import com.au.module_android.glide.preInitGlide

/**
 * @author allan
 * @date :2023/11/7 14:32
 * @description: 使用CommonInitApplication做为基础的application父类或者直接使用
 */
open class CommonInitApplication : Application() {
    companion object {
        private val resumedActivities = mutableListOf<Activity>()

        /** 多窗口下优先选择有焦点的 Activity，其次选择最近恢复且窗口可见的 Activity。 */
        @get:MainThread
        val foregroundActivity: Activity?
            get() {
                var latestVisible: Activity? = null
                for (activity in resumedActivities.asReversed()) {
                    if (activity.isFinishing || activity.isDestroyed) continue
                    val decor = activity.window?.peekDecorView() ?: continue
                    if (!decor.isAttachedToWindow || !decor.isShown) continue
                    if (decor.hasWindowFocus()) return activity
                    if (latestVisible == null) latestVisible = activity
                }
                return latestVisible
            }
    }

    data class FirstInitialConfig(
        val isInitSharedPrefHook:Boolean = false,
        val isEnableToutiaoScreenAdapter:Boolean = false,
        /**
         * 日志tag
         */
        val tag : String? = null
    )

    open fun config() : FirstInitialConfig? = null

    protected fun init(context: Application): Application {
        UncaughtExceptionHandlerObj.init()//

//        DeviceIdentifier.register(context)

        val initConfig = config() ?: FirstInitialConfig()
        if(initConfig.isEnableToutiaoScreenAdapter) { ToutiaoScreenAdapter.init(context) }
        if(initConfig.isInitSharedPrefHook) { optimizeSpTask() }
        if(initConfig.tag != null) LogTag.TAG = initConfig.tag

        ProcessLifecycleOwner.get().lifecycle.addObserver(GlobalBackgroundCallback)

        Globals.firstInitialOnCreateData.setValueSafe(Unit)
        return context
    }

    override fun onCreate() {
        Globals.internalApp = this
        if (BuildConfig.DEBUG) {
            System.setProperty("kotlinx.coroutines.debug", "on")
        }
        super.onCreate()
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumedActivities.add(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                resumedActivities.remove(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                resumedActivities.remove(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
        init(this)
        preInitGlide(this)
    }
}
