package com.au.module_androidui.ui.base

import android.os.Bundle
import androidx.fragment.app.Fragment

/**
 * 为 Fragment 页面提供窗口策略和对话框结果支持。
 *
 * 业务页面应继承 `BindingFragment` 或 `ViewFragment`。
 */
open class AbsFragment : Fragment(), IFullWindow {
    open fun isAutoHideIme() = false

    /**
     * 向承载当前内容页的 Dialog 所在 FragmentManager 返回结果。
     */
    protected fun setDialogFragmentResult(requestKey: String, bundle: Bundle) {
        findDialog(this)?.parentFragmentManager?.setFragmentResult(requestKey, bundle)
    }

    override fun immersiveMode() : ImmersiveMode = ImmersiveMode.PaddingBars
}
