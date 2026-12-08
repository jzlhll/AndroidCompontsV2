package com.au.module_android

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.annotation.MainThread
import androidx.lifecycle.ProcessLifecycleOwner
import com.au.module_android.crash.UncaughtExceptionHandlerObj
import com.au.module_android.init.GlobalBackgroundCallback
import com.au.module_android.init.optimizeSpTask
import com.au.module_android.log.LogTag
import com.au.module_android.glide.preInitGlide
import com.au.module_android.utils.hasLargeDisplay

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
        /**
         * 日志tag
         */
        val tag : String? = null
    )

    open fun config() : FirstInitialConfig? = null

    /** 返回 true 时接管该 ComponentActivity 的屏幕方向，小屏请求竖屏，大屏交由系统决定。 */
    protected open fun isScreenOrientationManaged(activity: Activity): Boolean = false

    protected fun init(context: Application): Application {
        UncaughtExceptionHandlerObj.init()//

//        DeviceIdentifier.register(context)

        val initConfig = config() ?: FirstInitialConfig()
        if(initConfig.isInitSharedPrefHook) { optimizeSpTask() }
        if(initConfig.tag != null) LogTag.TAG = initConfig.tag

        context.registerActivityLifecycleCallbacks(ScreenOrientationCallbacks(::isScreenOrientationManaged))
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

/** 在白名单页面创建前和配置变化时更新屏幕方向请求。 */
private class ScreenOrientationCallbacks(
    private val isManagedActivity: (Activity) -> Boolean
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity !is ComponentActivity) return
        if (!isManagedActivity(activity)) return

        updateRequestedOrientation(activity)
        activity.addOnConfigurationChangedListener { updateRequestedOrientation(activity) }
    }

    private fun updateRequestedOrientation(activity: Activity) {
        val orientation = if (!activity.hasLargeDisplay()) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != orientation) {
            activity.requestedOrientation = orientation
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
