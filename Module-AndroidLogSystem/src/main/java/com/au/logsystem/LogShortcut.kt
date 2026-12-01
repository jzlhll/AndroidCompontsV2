package com.au.logsystem

import android.view.Gravity
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.navigation.NavDestination.Companion.hierarchy
import com.au.module_android.click.onClick
import com.au.module_android.utils.dp
import com.au.module_androidui.ui.AbsNav2Activity

/** 挂在宿主窗口上的日志入口，日志页面内隐藏。 */
fun AbsNav2Activity.attachLogShortcut() {
    val decor = window.decorView as FrameLayout
    val shortcut = layoutInflater.inflate(R.layout.log_system_float_btn, decor, false)
    val params = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
        setMargins(0, 0, 20.dp, 24.dp)
    }
    decor.addView(shortcut, params)
    shortcut.onClick { navController.navigate(R.id.logFlow) }
    navController.addOnDestinationChangedListener { _, destination, _ ->
        shortcut.isVisible = destination.hierarchy.none { it.id == R.id.logFlow }
    }
}
