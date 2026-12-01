package com.au.module_androidui.ui.base

import android.os.Bundle
import androidx.fragment.app.Fragment

/** Fragment 页面的窗口策略与对话框结果支持。 */
@Deprecated("基础框架的一环，请使用BindingFragment或者ViewFragment")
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
