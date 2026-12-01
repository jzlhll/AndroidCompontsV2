package com.au.audiorecordplayer

import android.content.pm.ActivityInfo
import android.content.Intent
import android.os.Bundle
import com.au.module_androidui.ui.AbsNav2Activity

class MediaGalleryActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navController.addOnDestinationChangedListener { _, page, _ ->
            requestedOrientation = when (page.id) {
                R.id.mediaGalleryFragment, R.id.screenEffectOverlay -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        if (savedInstanceState == null) openEffect(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openEffect(intent)
    }

    private fun openEffect(intent: Intent) {
        if (intent.component?.className == "$packageName.ScreenEffectActivity" &&
            navController.currentDestination?.id != R.id.screenEffectOverlay) {
            navController.navigate(R.id.screenEffectOverlay)
        }
    }
}
