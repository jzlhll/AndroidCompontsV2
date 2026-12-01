package com.allan.autoclickfloat

import android.content.pm.ActivityInfo
import kotlin.time.Duration.Companion.milliseconds
import com.au.module_androidui.ui.AbsNav2Activity
import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.allan.autoclickfloat.accessibility.AutoClickFloatAccessService
import com.allan.autoclickfloat.activities.startup.OnlyFloatPermissionViewModel
import com.allan.autoclickfloat.consts.Const
import com.au.module_simplepermission.hasPermission
import com.au.module_android.utils.launchOnUi
import com.au.module_android.log.logd
import com.au.module_androidui.dialogs.ConfirmCenterDialog
import com.au.module_simplepermission.hasFloatWindowPermission
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/**
 * @author allan
 * @date :2024/4/17 11:43
 * @description:
 */
class AllPermissionActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    private val viewModel by lazy { ViewModelProvider(this)[OnlyFloatPermissionViewModel::class.java] }

    private var pendingAlarm = false
    private var enabledFromServiceJob:Job? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.d(Const.TAG, "onDestroy: ")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navController.addOnDestinationChangedListener { _, page, _ ->
            requestedOrientation = when (page.id) {
                R.id.allFeaturesFragment, R.id.permissionsRequestFragment, R.id.autoContinuousClickActivityFragment, R.id.recordProjectsAllFragment, R.id.nongyaoFragment -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        val className = packageManager.getLaunchIntentForPackage(packageName)?.component?.className
        Log.d(Const.TAG, "onCreate: $className")

        pendingAlarm = savedInstanceState?.getBoolean("pendingAlarm") == true
        if (savedInstanceState == null) parseStartIntent(intent)

        viewModel.allPermissionEnabled.observeUnStick(this) { it ->
            when (it) {
                OnlyFloatPermissionViewModel.STATE_NO_FLOAT_WINDOW -> {
                    showPermissionsRequest()
                }
                OnlyFloatPermissionViewModel.STATE_ALL_PERMISSION_ENABLE -> {
                    showAllFeatures()
                }
            }
        }

        AutoClickFloatAccessService.isEnabledLiveData.observe(this) {
            enabledFromServiceJob?.cancel()
            enabledFromServiceJob = lifecycleScope.launchOnUi {
                delay(1000.milliseconds)
                viewModel.getPermission(this@AllPermissionActivity)
                delay(2000.milliseconds)
                viewModel.getPermission(this@AllPermissionActivity)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseStartIntent(intent)
    }

    private fun parseStartIntent(intent: Intent?) {
        if (intent?.getStringExtra("alarm") == "alarmIsComingWhenNoStartActivity") {
            intent.removeExtra("alarm")
            pendingAlarm = true
            if (hasFloatWindowPermission() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) showAllFeatures()
        }
    }

    override fun onResume() {
        super.onResume()
        val hasBootReceiverPermission = hasPermission(Manifest.permission.RECEIVE_BOOT_COMPLETED)
        logd { "onResume All permissionActivity hasBootReceiverPermission $hasBootReceiverPermission" }
        viewModel.getPermission(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pendingAlarm", pendingAlarm)
        super.onSaveInstanceState(outState)
    }

    fun showPermissionsRequest() {
        if (supportFragmentManager.isStateSaved || navController.currentDestination?.id == R.id.permissionsRequestFragment) return
        navController.navigate(R.id.permissionsRequestFragment, null,
            androidx.navigation.NavOptions.Builder().setPopUpTo(R.id.allFeaturesFragment, false).build())
    }

    fun showAllFeatures() {
        if (supportFragmentManager.isStateSaved) return
        if (navController.currentDestination?.id == R.id.permissionsRequestFragment) navController.popBackStack()
        if (pendingAlarm) {
            pendingAlarm = false
            navController.navigate(R.id.autoFsScreenOnFragment, null,
                androidx.navigation.NavOptions.Builder().setLaunchSingleTop(true).build())
        }
    }

    companion object {
        fun checkGotoAllPermissionActivity(fragment: Fragment) {
            val ac = fragment.requireActivity()
            if (!ac.hasFloatWindowPermission()) {
                ConfirmCenterDialog.show(fragment.childFragmentManager,
                    "请授权悬浮窗权限。",
                    "点击回到首页，重新申请权限。",
                    "好的") {
                    val activity = fragment.requireActivity()
                    (activity as AllPermissionActivity).showPermissionsRequest()
                }
            }
        }
    }
}