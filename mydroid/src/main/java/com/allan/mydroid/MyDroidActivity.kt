package com.allan.mydroid

import com.au.logsystem.attachLogShortcut
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavController
import android.net.Uri
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import com.au.module_android.utils.parcelableArrayListExtraCompat
import com.au.module_android.utils.parcelableExtraCompat
import com.au.module_android.utilsmedia.isFromMyApp
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.allan.mydroid.views.send.SendListSelectorFragment
import com.au.module_android.log.logEx
import com.au.module_android.utils.changeBarsColor
import com.au.module_androidui.ui.AbsNav2Activity

/** MyDroid 唯一业务 Activity，统一承载官方 Fragment Navigation。 */
class MyDroidActivity : AbsNav2Activity(R.layout.activity_my_droid, R.id.myDroidNavHost) {
    private val shareImport: ShareImportViewModel by viewModel()

    private val destinationChangedListener =
        NavController.OnDestinationChangedListener { _, destination, _ ->
            updateKeepScreenOn(destination.id)
            val statusBarTextDark = when (destination.id) {
                R.id.sendListSelectorFragment,
                R.id.sendListFilesFragment,
                R.id.receiveFromH5Fragment -> false
                else -> null
            }
            changeBarsColor(statusBarTextDark = statusBarTextDark)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receiveShare(intent)
        attachLogShortcut()
        navController.addOnDestinationChangedListener(destinationChangedListener)
        val progress = findViewById<View>(R.id.shareImportProgress)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                shareImport.stateFlow.collect { state ->
                    progress.isVisible = state == ShareImportViewModel.State.Loading
                    when (state) {
                        ShareImportViewModel.State.Ready -> {
                            navController.openSendSelector()
                            shareImport.consume()
                        }
                        ShareImportViewModel.State.Failed -> {
                            Toast.makeText(this@MyDroidActivity, R.string.something_error, Toast.LENGTH_SHORT).show()
                            shareImport.consume()
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    private fun receiveShare(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return
        val uris = try {
            val streams = if (intent.action == Intent.ACTION_SEND) {
                listOfNotNull(intent.parcelableExtraCompat<Uri>(Intent.EXTRA_STREAM))
            } else {
                intent.parcelableArrayListExtraCompat<Uri>(Intent.EXTRA_STREAM).orEmpty()
            }
            buildSet {
                addAll(streams)
                intent.clipData?.let { clip ->
                    for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(::add)
                }
            }.toList()
        } catch (e: RuntimeException) {
            "".logEx(throwable = e) { "Read shared intent failed" }
            emptyList()
        }
        when {
            uris.isEmpty() || uris.any { it.scheme != "content" } ->
                Toast.makeText(this, R.string.something_error, Toast.LENGTH_SHORT).show()
            uris.any { it.isFromMyApp(this) } ->
                Toast.makeText(this, R.string.import_to_send_list_hint, Toast.LENGTH_SHORT).show()
            else -> shareImport.importFiles(uris)
        }
    }

    private fun updateKeepScreenOn(destinationId: Int) {
        val keepScreenOn = when (destinationId) {
            R.id.receiveFromH5Fragment,
            R.id.sendListFilesFragment,
            R.id.textChatRoomFragment,
            R.id.connectToHostFragment -> true
            else -> false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setTurnScreenOn(keepScreenOn)
        }
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onDestroy() {
        navController.removeOnDestinationChangedListener(destinationChangedListener)
        super.onDestroy()
    }
}

fun NavController.openSendSelector() {
    val args = Bundle().apply { putBoolean(SendListSelectorFragment.KEY_AUTO_ENTER_SEND_VIEW, true) }
    navigate(R.id.sendListSelectorFragment, args, NavOptions.Builder()
        .setPopUpTo(R.id.myDroidAllFragment, false)
        .setLaunchSingleTop(true)
        .setEnterAnim(com.au.module_androidui.R.anim.activity_open_enter)
        .setExitAnim(com.au.module_androidui.R.anim.activity_open_exit)
        .setPopEnterAnim(com.au.module_androidui.R.anim.activity_close_enter)
        .setPopExitAnim(com.au.module_androidui.R.anim.activity_close_exit)
        .build())
}
