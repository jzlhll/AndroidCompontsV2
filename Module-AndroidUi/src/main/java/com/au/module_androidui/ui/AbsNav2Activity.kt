package com.au.module_androidui.ui

import android.os.Bundle
import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.doOnAttach
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.annotation.IdRes
import androidx.annotation.LayoutRes
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import com.au.module_androidui.ui.base.IFullWindow
import com.au.module_androidui.ui.base.ImmersiveMode
import com.au.module_androidui.ui.base.AbsActivity
import com.au.module_androidui.ui.base.AbsFragment
import java.util.WeakHashMap

/**
 * 适用于使用 Jetpack Navigation 2 管理 Fragment 导航的单 Activity 架构。
 * 宿主保持 FullImmersive，在 NavHostFragment 直接管理的各页面根 View 上分别应用系统栏避让策略。
 */
abstract class AbsNav2Activity(
    @LayoutRes private val layoutResId: Int,
    @IdRes private val navHostId: Int,
) : AbsActivity() {
    private val navHostFragment: NavHostFragment
        get() = supportFragmentManager.findFragmentById(navHostId) as NavHostFragment

    val navController: NavController get() = navHostFragment.navController

    final override fun isAutoHideIme(): Boolean {
        val page = navHostFragment.childFragmentManager.primaryNavigationFragment
        return (page as? AbsFragment)?.isAutoHideIme() ?: false
    }

    final override fun immersiveMode() = ImmersiveMode.FullImmersive()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(layoutResId)
        val host = navHostFragment
        host.childFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: FragmentManager, fragment: Fragment, view: View, savedInstanceState: Bundle?) {
                val entry = navController.currentBackStackEntry ?: return
                val destination = entry.destination as? androidx.navigation.fragment.FragmentNavigator.Destination ?: return
                if (destination.className == fragment.javaClass.name) {
                    view.setTag(com.au.module_androidui.R.id.navPageEntry, entry)
                }
            }

            override fun onFragmentResumed(fm: FragmentManager, fragment: Fragment) {
                if (fm.primaryNavigationFragment === fragment) {
                    fragment.view?.setTag(com.au.module_androidui.R.id.navPageEntry, navController.currentBackStackEntry)
                }
            }
        }, false)
        host.viewLifecycleOwnerLiveData.observe(this) { owner ->
            if (owner != null) installPageInsets(host.requireView() as FragmentContainerView)
        }
    }

    private fun installPageInsets(container: FragmentContainerView) {
        val appliedPadding = WeakHashMap<View, Insets>()
        ViewCompat.setOnApplyWindowInsetsListener(container) { _, insets ->
            for (root in container.children) {
                val fragment = FragmentManager.findFragment<Fragment>(root)
                val mode = (fragment as? IFullWindow)?.immersiveMode() ?: ImmersiveMode.PaddingBars
                val remaining = mode.applyWindowInsets(insets) { padding ->
                    val previous = appliedPadding[root] ?: Insets.NONE
                    if (padding != previous) {
                        // 只调整框架增加的间距，保留页面自身的 padding。
                        root.setPadding(
                            root.paddingLeft - previous.left + padding.left,
                            root.paddingTop - previous.top + padding.top,
                            root.paddingRight - previous.right + padding.right,
                            root.paddingBottom - previous.bottom + padding.bottom,
                        )
                        appliedPadding[root] = padding
                    }
                }
                ViewCompat.dispatchApplyWindowInsets(root, remaining)
            }
            // 各根 View 已收到自己的剩余 Insets，结束 FragmentContainerView 的默认子级分发。
            WindowInsetsCompat.CONSUMED
        }
        container.doOnAttach { ViewCompat.requestApplyInsets(it) }
    }
}
