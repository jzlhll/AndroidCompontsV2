package com.au.module_androidui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.annotation.IntRange
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_STOP
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentResultListener
import com.au.module_android.utils.*
import com.au.module_androidui.R
import com.au.module_androidui.ui.base.AbsBottomDialog
import com.au.module_androidui.ui.base.BeforeDismissBottomSheetDialog
import com.au.module_androidui.ui.base.BeforeDismissBottomSheetDialog.Companion.DEFAULT_TOP_DRAG_AREA_HEIGHT_DP
import com.au.module_androidui.ui.observeBottomSheetMaxWidth
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlin.math.max
import kotlin.math.min

/**
 * FragmentBottomSheetDialog
 */
class FragmentBottomSheetDialog() : AbsBottomDialog(false) {
    companion object {
        /**
         * 监听 BottomSheet 内容 Fragment 返回的结果。
         */
        fun setFragmentResultListener(
            f: Fragment,
            requestKey: String,
            listener: FragmentResultListener,
        ) {
            f.childFragmentManager.setFragmentResultListener(
                requestKey,
                f.viewLifecycleOwner,
                listener,
            )
        }

        /**
         * @param manager 基于哪个fragment的childFragmentManger而弹出。
         * @param fgBundle 创建的内容Fragment携带了arguments
         * @param height 取值范围为0~Int.MAX_VALUE；0时按内容自适应高度，大于0时尽量以给定高度为准，但最大不会超过screenHeight-statusBarHeight，传Int.MAX_VALUE可占满该最大值
         * @param backgroundColor 弹窗根布局背景色；为null时不额外设置
         * @param paddingMode 是否需要padding模式, 指的是没有横杠，左右两边有padding
         * @param showHeadLine 是否需要显示headLine
         * @param dragOnlyFromTop 是否只允许从顶部区域开始拖动弹窗
         * @param dispatchInsetsAnimation 是否向弹窗内容分发 Insets 动画事件
         * @param topDragAreaHeightDp 限制拖动起点时，顶部区域的高度，单位为 dp
         */
        inline fun <reified T : Fragment> show(
            manager: FragmentManager,
            fgBundle: Bundle? = null,
            @IntRange(from = 0)
            height: Int = 0,
            @ColorInt
            backgroundColor: Int? = null,
            paddingMode:Boolean = false,
            canCancel:Boolean = true,
            showHeadLine: Boolean = true,
            dragOnlyFromTop: Boolean = false,
            dispatchInsetsAnimation: Boolean = true,
            topDragAreaHeightDp: Int = DEFAULT_TOP_DRAG_AREA_HEIGHT_DP,
        ): FragmentBottomSheetDialog {
            if (height < 0) {
                throw IllegalArgumentException("height must be >= 0")
            }
            val dialog = FragmentBottomSheetDialog()
            dialog.arguments = Bundle().also {
                it.putSerializable("fgClass", T::class.java)
                it.putBoolean("paddingMode", paddingMode)
                if (fgBundle != null) {
                    it.putBundle("fgBundle", fgBundle)
                }
                it.putInt("height", height)
                if (backgroundColor != null) {
                    it.putInt("backgroundColor", backgroundColor)
                }
                it.putBoolean("canCancel", canCancel)
                it.putBoolean("showHeadLine", showHeadLine)
                it.putBoolean("dragOnlyFromTop", dragOnlyFromTop)
                it.putBoolean("dispatchInsetsAnimation", dispatchInsetsAnimation)
                it.putInt("topDragAreaHeightDp", topDragAreaHeightDp)
            }
            dialog.show(manager, "FragmentContainBottomSheetDialog")
            return dialog
        }

        /**
         * @param manager 基于哪个fragment的childFragmentManger而弹出。
         * @param fgBundle 创建的内容Fragment携带了arguments
         * @param maxHeightInset 从最大可用高度screenHeight-statusBarHeight中再额外减去的高度，取值范围为0~Int.MAX_VALUE
         * @param backgroundColor 弹窗根布局背景色；为null时不额外设置
         * @param paddingMode 是否需要padding模式, 指的是没有横杠，左右两边有padding
         * @param showHeadLine 是否需要显示headLine
         * @param dragOnlyFromTop 是否只允许从顶部区域开始拖动弹窗
         * @param dispatchInsetsAnimation 是否向弹窗内容分发 Insets 动画事件
         * @param topDragAreaHeightDp 限制拖动起点时，顶部区域的高度，单位为 dp
         */
        inline fun <reified T : Fragment> showWithMaxHeightInset(
            manager: FragmentManager,
            fgBundle: Bundle? = null,
            @IntRange(from = 0)
            maxHeightInset: Int = 0,
            @ColorInt
            backgroundColor: Int? = null,
            paddingMode:Boolean = false,
            canCancel:Boolean = true,
            showHeadLine: Boolean = true,
            dragOnlyFromTop: Boolean = false,
            dispatchInsetsAnimation: Boolean = true,
            topDragAreaHeightDp: Int = DEFAULT_TOP_DRAG_AREA_HEIGHT_DP,
        ): FragmentBottomSheetDialog {
            if (maxHeightInset < 0) {
                throw IllegalArgumentException("maxHeightInset must be >= 0")
            }
            val dialog = FragmentBottomSheetDialog()
            dialog.arguments = Bundle().also {
                it.putSerializable("fgClass", T::class.java)
                it.putBoolean("paddingMode", paddingMode)
                if (fgBundle != null) {
                    it.putBundle("fgBundle", fgBundle)
                }
                // inset模式与height模式分离；这里固定按最大高度模式处理，再额外扣减maxHeightInset。
                it.putInt("height", Int.MAX_VALUE)
                it.putInt("maxHeightInset", maxHeightInset)
                if (backgroundColor != null) {
                    it.putInt("backgroundColor", backgroundColor)
                }
                it.putBoolean("canCancel", canCancel)
                it.putBoolean("showHeadLine", showHeadLine)
                it.putBoolean("dragOnlyFromTop", dragOnlyFromTop)
                it.putBoolean("dispatchInsetsAnimation", dispatchInsetsAnimation)
                it.putInt("topDragAreaHeightDp", topDragAreaHeightDp)
            }
            dialog.show(manager, "FragmentContainBottomSheetDialog")
            return dialog
        }
    }

    private val fgClass by unsafeLazy {
        arguments?.serializableCompat<Class<Fragment>>("fgClass")
    }
    private val fgBundle by unsafeLazy { arguments?.getBundle("fgBundle") }
    private val height by unsafeLazy { arguments?.getInt("height") ?: 0 }
    private val maxHeightInset by unsafeLazy { arguments?.getInt("maxHeightInset") ?: 0 }
    private val backgroundColor by unsafeLazy {
        if (arguments?.containsKey("backgroundColor") == true) arguments?.getInt("backgroundColor") else null
    }

    private val fragment by unsafeLazy { fgClass?.getDeclaredConstructor()?.newInstance() }
    private val canCancel by unsafeLazy { arguments?.getBoolean("canCancel") ?: true }

    private val paddingMode by unsafeLazy { arguments?.getBoolean("paddingMode", false) ?: false}

    private val showHeadLine by unsafeLazy { arguments?.getBoolean("showHeadLine", true) ?: true}
    private val dragOnlyFromTop by unsafeLazy { arguments?.getBoolean("dragOnlyFromTop", false) ?: false }

    override fun onCreatingView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val layoutId = if (paddingMode) { R.layout.dialog_bottomsheet_padding } else { R.layout.dialog_bottomsheet }
        val root = inflater.inflate(layoutId, container, false)
        (dialog as? BeforeDismissBottomSheetDialog)?.let {
            it.topDragAreaHeightDp = arguments?.getInt("topDragAreaHeightDp", DEFAULT_TOP_DRAG_AREA_HEIGHT_DP)
                ?: DEFAULT_TOP_DRAG_AREA_HEIGHT_DP
            it.dragOnlyFromTop = dragOnlyFromTop
        }
        backgroundColor?.let {
            val bg = ViewBackgroundBuilder()
                .setBackground(it)
                .setCornerRadius(topLeft = 24f.dp, topRight = 24f.dp, 0f, 0f)
            root.background = bg.build()
        }

        val fcv = root.findViewById<FragmentContainerView>(R.id.fcv)

        val headLine = root.findViewById<View>(R.id.headLine)
        headLine?.visibility = if (showHeadLine) View.VISIBLE else View.GONE

        val fragment = this.fragment
        if (fragment != null) {
            //最大高度限定实现
            val screenSize = requireActivity().getScreenFullSize()
            val staAndNavHeight = requireActivity().currentStatusBarAndNavBarHeight() //在dialog中使用。已经渲染好了。这肯定是ok了的。
            val statusBarHeight = staAndNavHeight?.first ?: 0
            val navigationBarHeight = staAndNavHeight?.second ?: 0

            val maxHeightBase = screenSize.second - statusBarHeight
            val maxHeight = max(maxHeightBase - maxHeightInset, 0)
            val height = this.height

            if (height == 0) {
                // behavior.maxHeight 只限制最大可达高度，实际仍会按内容高度自适应显示。
                // 这里的最大高度等于screenHeight-statusBarHeight-maxHeightInset。
                dialog.asOrNull<BottomSheetDialog>()?.behavior?.let { behavior->
                    behavior.maxHeight = maxHeight
                }
            } else {
                // else分支约定优先使用传入高度，但最终会限制在最大全屏高度screenHeight-statusBarHeight-maxHeightInset以内。
                // 转成Long后再相加，避免传Int.MAX_VALUE时叠加navigationBarHeight发生溢出。
                val targetHeight = height.toLong() + (if (isPaddingNavigationBarHeight) navigationBarHeight.toLong() else 0L)
                val fixHeight = min(targetHeight, maxHeight.toLong()).toInt()
                root.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, fixHeight)
            }

            fgBundle?.let {
                fragment.arguments = it
            }

            childFragmentManager.beginTransaction().also {
                it.replace(fcv.id, fragment, null)
                it.commitNow()
            }
        } else {
            dismiss()
        }

        return root
    }

    private var stopObservingPageWidth: (() -> Unit)? = null

    override fun onStart() {
        if (arguments?.getBoolean("dispatchInsetsAnimation", true) == false) {
            window?.decorView?.let { decorView ->
                // 显示前拦截动画事件，避免 Material 临时平移弹窗。系统栏间距由 AbsBottomDialog 应用。
                ViewCompat.setWindowInsetsAnimationCallback(
                    decorView,
                    object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
                        override fun onProgress(
                            insets: WindowInsetsCompat,
                            runningAnimations: MutableList<WindowInsetsAnimationCompat>,
                        ): WindowInsetsCompat = insets
                    },
                )
            }
        }
        super.onStart()
        val sheetDialog = dialog as? BottomSheetDialog ?: return
        val sheet = sheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        val behavior = sheetDialog.behavior
        stopObservingPageWidth = requireActivity().observeBottomSheetMaxWidth { maxWidth ->
            if (behavior.maxWidth != maxWidth) {
                behavior.maxWidth = maxWidth
                sheet.requestLayout()
            }
        }
    }

    override fun onStop() {
        stopObservingPageWidth?.invoke()
        stopObservingPageWidth = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (!canCancel) {
            setCancelable(false)
        }
    }
}
