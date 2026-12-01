package com.au.jobstudy

import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.au.module_androidui.ui.AbsNav2Activity

class MainActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
    }
}
