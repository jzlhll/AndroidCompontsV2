package com.allan.frameplayer

import android.os.Process
import com.au.module_android.CommonInitApplication
import com.au.module_android.Globals
import com.au.module_android.log.loge
import com.au.module_android.utils.launchOnIOThread
import java.io.File

/** 每次进程启动时清理其他 PID 留下的视频缓存。 */
class FramePlayerApp : CommonInitApplication() {
    val importDirectory by lazy { File(cacheDir, "video-imports/" + Process.myPid()) }

    override fun onCreate() {
        super.onCreate()
        Globals.mainScope.launchOnIOThread {
            importDirectory.parentFile?.listFiles()?.forEach { entry ->
                if (entry != importDirectory && !entry.deleteRecursively()) {
                    loge { "Cannot remove stale video import: " + entry.name }
                }
            }
        }
    }
}
