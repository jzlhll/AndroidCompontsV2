package com.allan.autoclickfloat.activities.autofs

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import com.au.module_android.utils.myShowSystemUI
import com.au.module_androidui.ui.finishPage
import android.app.KeyguardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.WindowManager
import com.allan.autoclickfloat.activities.autofs.spider.SpiderFragment
import com.allan.autoclickfloat.activities.autofs.spider.checkhtml.AbstractCheckHtml
import com.allan.autoclickfloat.activities.autofs.spider.checkhtml.CheckHtmlArgs
import com.allan.autoclickfloat.activities.autofs.spider.filter.DnSpiderWebViewFilter
import com.allan.autoclickfloat.databinding.FragmentFsScreenOnBinding
import com.au.module_android.Globals
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_android.log.logd
import com.au.module_android.log.logdNoFile
import com.au.module_android.utils.myHideSystemUI
import com.au.module_androidui.ui.startOutActivity

class AutoFsScreenOnFragment : BindingFragment<FragmentFsScreenOnBinding>() {
    private var leaveOnResume = false
    private var jump = true

    private val launchTargetPkg = "com.ss.android.lark"
    private val parseUrl = "https://blog.csdn.net/jzlhll123/article/details/145456286"

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        val activity = requireActivity()

        activity.apply {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            myHideSystemUI()
        }

        Globals.mainHandler.post {
            binding.fragContainerId.getFragment<SpiderFragment?>()?.webView?.let { spiderWebView->
                spiderWebView.filter = DnSpiderWebViewFilter()
                spiderWebView.checkHtml = object : AbstractCheckHtml() {
                    override fun checkHtml(html: String): CheckHtmlArgs {
                        val autoFsDot = "autofs."
                        if (html.contains(autoFsDot)) {
                            val index = html.indexOf(autoFsDot) + autoFsDot.length
                            val nextDotIndex = html.indexOf(".", index)
                            val moreStr = html.substring(index, nextDotIndex)
                            logdNoFile { moreStr }
                            if (moreStr == "disable") {
                                jump = false
                            }
                        }
                        return CheckHtmlArgs(false)
                    }
                }
                spiderWebView.loadUrl(parseUrl)
            }
        }

        AutoFsObj.checkAndStartNextAlarm(activity)

        logd { "delay do launch jump=$jump, " + isNetworkAvailable(activity) }
        viewLifecycleOwner.lifecycleScope.launch {
            delay(8000.milliseconds)
            if (isResumed) delayWork()
        }
    }

    private fun delayWork() {
        if (jump) {
            val context = Globals.app
            val pm = context.packageManager

            val intent = pm.getLaunchIntentForPackage(launchTargetPkg)
            if (intent != null) {
                logd { "delay toast launch success!!!" }
                context.startOutActivity(intent)
            } else {
                logd { "delay toast no launch!!!" }
            }
        }

        finishPage()
    }

    override fun onDestroyView() {
        requireActivity().apply {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            myShowSystemUI()
        }
        super.onDestroyView()
    }

    override fun onStop() {
        super.onStop()
        if (!requireActivity().isChangingConfigurations) leaveOnResume = !finishPage()
    }

    override fun onResume() {
        super.onResume()
        if (leaveOnResume && finishPage()) return
        val ac = requireActivity()
        val km = ac.getSystemService(Context.KEYGUARD_SERVICE) as (KeyguardManager)
        km.requestDismissKeyguard(ac, object : KeyguardManager.KeyguardDismissCallback() {
        })
    }

    fun isNetworkAvailable(context: Context): String {
        try {
            val connectivityManager = context.getSystemService(
                Context.CONNECTIVITY_SERVICE
            ) as ConnectivityManager

            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)
            if (capabilities != null) {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return "Has TRANSPORT_WIFI"
                }
            }
            if (capabilities != null) {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    return "Has TRANSPORT_CELLULAR"
                }
            }

            if (capabilities != null) {
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    return "Has TRANSPORT_ETHERNET"
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return "No Network " + e.message
        }

        return "No Network!"
    }

}