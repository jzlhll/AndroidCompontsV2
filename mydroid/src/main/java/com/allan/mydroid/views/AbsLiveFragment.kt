package com.allan.mydroid.views

import android.os.Bundle
import androidx.annotation.CallSuper
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.viewbinding.ViewBinding
import com.allan.mydroid.R
import com.allan.mydroid.api.MyDroidMode
import com.allan.mydroid.bt.BleIpAdvertiser
import com.allan.mydroid.globals.GlobalDroidServerObj
import com.allan.mydroid.network.GlobalNetworkMonitorObj
import com.au.module_android.Globals
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_android.utils.launchRepeatOnStarted
import com.au.module_androidui.dialogs.ConfirmBottomSingleDialog
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import java.util.UUID

abstract class AbsLiveFragment<VB: ViewBinding> : BindingFragment<VB>() {
    /** 子类返回当前 live 服务模式。 */
    abstract fun getMode(): MyDroidMode
    companion object {
        private const val KEY_TEXT_CHAT_ROOM_ID = "live_text_chat_room_id"

    }

    /**
     * host 端 BLE IP 广播辅助类。BtPermissionHelp 必须在 Fragment 成员变量初始化阶段构造,
     * 这里随 AbsLiveFragment 成员变量初始化一并完成。三个对等子页面共用。
     */
    protected val bleIpAdvertiser = BleIpAdvertiser(this)

    /** 子类可关闭广播(默认开); 当前三个子类都是 host 端, 默认 true。 */
    protected open val shouldAdvertiseIp: Boolean = true

    val whenIpNullShowExitDialog: Boolean = true
    val autoExistLongTimeInActive: Boolean = true

    var waitDialog:ConfirmBottomSingleDialog? = null

    private val networkMonitor : GlobalNetworkMonitorObj by inject()
    private val globalDroidServer : GlobalDroidServerObj by inject()
    private val livePageToken = Any()
    private var textChatRoomId: String? = null

    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = getMode()
        if (mode == MyDroidMode.TextChat) {
            textChatRoomId = savedInstanceState?.getString(KEY_TEXT_CHAT_ROOM_ID) ?: UUID.randomUUID().toString()
        }
        globalDroidServer.enterLivePage(livePageToken, mode, textChatRoomId)
    }

    @CallSuper
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        textChatRoomId?.let { outState.putString(KEY_TEXT_CHAT_ROOM_ID, it) }
    }

    @CallSuper
    override fun onBindingCreated(savedInstanceState: Bundle?) {
        if (autoExistLongTimeInActive) {
            launchRepeatOnStarted {
                globalDroidServer.aliveStoppedFlow.collect {
                    val host = requireActivity()
                    if (findNavController().popBackStack()) {
                        host.lifecycleScope.launch {
                            delay(1500.milliseconds)
                            if (host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                                !host.supportFragmentManager.isStateSaved) {
                                ConfirmBottomSingleDialog.show(host.supportFragmentManager,
                                    Globals.app.getString(R.string.tips),
                                    Globals.app.getString(R.string.inactivity_message),
                                    Globals.app.getString(R.string.action_confirm),
                                ) { it.dismissAllowingStateLoss() }
                            }
                        }
                    }
                }
            }
        }

        if (whenIpNullShowExitDialog) {
            viewLifecycleOwner.lifecycleScope.launch {
                viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    networkMonitor.networkFlow.collect { status ->
                        if (status == GlobalNetworkMonitorObj.NetworkStatus.Uninitialized) return@collect
                        if (status == GlobalNetworkMonitorObj.NetworkStatus.Disconnected) {
                            if (waitDialog == null) {
                                ConfirmBottomSingleDialog.show(childFragmentManager, getString(R.string.tips),
                                    getString(R.string.exit_with_wifi_reminder),
                                    "OK",
                                    true) { d->
                                    waitDialog?.dismissAllowingStateLoss()
                                    waitDialog = null
                                    findNavController().popBackStack()
                                }.also { d->
                                    d.isCancelable = false
                                    waitDialog = d
                                }
                            }
                        } else {
                            waitDialog?.dismissAllowingStateLoss()
                            waitDialog = null
                        }
                    }
                }
            }
        }

        if (shouldAdvertiseIp) {
            bleIpAdvertiser.start()
        }
    }

    @CallSuper
    override fun onDestroyView() {
        waitDialog?.dismissAllowingStateLoss()
        waitDialog = null
        super.onDestroyView()
        if (shouldAdvertiseIp) {
            bleIpAdvertiser.stop()
        }
    }

    final override fun onDestroy() {
        globalDroidServer.leaveLivePage(livePageToken)
        super.onDestroy()
    }
}
