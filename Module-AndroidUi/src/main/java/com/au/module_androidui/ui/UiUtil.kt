package com.au.module_androidui.ui

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.viewbinding.ViewBinding
import com.au.module_android.Globals
import com.au.module_androidui.ui.base.ImmersiveMode
import java.lang.reflect.ParameterizedType

/**
 * 将class转为ParameterizedType，方便获取此类的类泛型
 */
private fun Class<*>?.getParameterizedType(): ParameterizedType? {
    if (this == null) {
        return null
    }
    val type = this.genericSuperclass
    return if (type == null || type !is ParameterizedType) {
        this.superclass.getParameterizedType()
    } else {
        type
    }
}

private fun <T> findViewBinding(javaClass:Class<*>, typeIndex:Int = 0) : Class<T>? {
    val parameterizedType = javaClass.getParameterizedType() ?: return null
    val actualTypeArguments = parameterizedType.actualTypeArguments
    val type = actualTypeArguments[typeIndex]
    if ((ViewBinding::class.java).isAssignableFrom(type as Class<*>)) {
        return type as Class<T>
    }
    return null
}

fun <T : ViewBinding> createViewBinding(self: Class<*>, inflater: LayoutInflater, container: ViewGroup?, attach: Boolean): T {
    var clz: Class<T>? = findViewBinding(self)
    //修正框架，允许往上寻找3层superClass的第一个泛型做为ViewBinding
    if (clz == null) {
        val superClass = self.superclass
        if (superClass != null) {
            clz = findViewBinding(superClass) ?: superClass.superclass?.let { findViewBinding(it) }
        }
    }
    if (clz == null) throw IllegalArgumentException("需要一个ViewBinding类型的泛型")
    return try {
        clz.getMethod(
            "inflate",
            LayoutInflater::class.java,
            ViewGroup::class.java,
            Boolean::class.java
        ).invoke(null, inflater, container, attach) as T
    } catch (_ : NoSuchMethodException) {
        createViewBindingMerged(clz, inflater, container)
    }
}

fun <T : ViewBinding> createViewBindingMerged(self: Class<*>, inflater: LayoutInflater, container: ViewGroup?): T {
    var clz: Class<T>? = findViewBinding(self)
    //修正框架，允许往上寻找3层superClass的第一个泛型做为ViewBinding
    if (clz == null) {
        val superClass = self.superclass
        if (superClass != null) {
            clz = findViewBinding(superClass) ?: superClass.superclass?.let { findViewBinding(it) }
        }
    }
    if (clz == null) throw IllegalArgumentException("需要一个ViewBinding类型的泛型")
    return clz.getMethod(
        "inflate",
        LayoutInflater::class.java,
        ViewGroup::class.java
    ).invoke(null, inflater, container) as T
}

/**
 * 暂时不继续往父类查找。
 */
fun <T : ViewBinding> createViewBindingT2(self: Class<*>, inflater: LayoutInflater, container:ViewGroup, isContentMergeXml:Boolean): T {
    val clz: Class<T> = findViewBinding(self, 1) ?: throw IllegalArgumentException("需要一个ViewBinding类型的泛型") //不再向上去找
    return if (isContentMergeXml) {
        clz.getMethod("inflate",
            LayoutInflater::class.java,
            ViewGroup::class.java).invoke(null, inflater, container) as T
    } else {
        //如果这里报错了，你需要检查你是否在xml中使用了merge标签。在框架中需要指定contentMergeXml为true
        clz.getMethod(
            "inflate",
            LayoutInflater::class.java,
            ViewGroup::class.java,
            Boolean::class.java
        ).invoke(null, inflater, null, false) as T
    }
}

/**
 * 如果是我们框架的代码，则可以用Fragment的来判断
 */
fun findCustomFragmentGetActivity(customFragment: Class<*>): Activity? {
    val found = Globals.activityList.find {
        it.javaClass == FragmentShellActivity::class.java && (it as FragmentShellActivity).fragmentClass == customFragment
    }
    return found
}

/**
 * 退出某个fragment承载的activity
 */
fun finishFragment(clz: Class<out Fragment>) {
    Globals.activityList.forEach {
        if (it is FragmentShellActivity && it.fragmentClass == clz) {
            it.finish()
        }
    }
}

/**
 * 退出多个fragment承载的activity
 */
fun finishFragments(classList: List<Class<out Fragment>>) {
    Globals.activityList.forEach {
        if (it is FragmentShellActivity) {
            val fragmentClass = it.fragmentClass
            if (fragmentClass != null && classList.contains(fragmentClass)) {
                it.finish()
            }
        }
    }
}

/**
 * 退出某个AbsFragment承载的activity
 */
fun finishAbsFragment(clz: Class<out Fragment>) {
    Globals.activityList.forEach {
        if (it is FragmentShellActivity && clz.isAssignableFrom(it.fragmentClass)) {
            it.finish()
        }
    }
}

/**
 * 在 android.R.id.content 上应用系统栏避让，并向内容分发剩余 Insets。
 */
fun ImmersiveMode.applyWindowInsets(root: View, insets: WindowInsetsCompat): WindowInsetsCompat {
    return applyWindowInsets(insets) { padding ->
        root.updatePadding(padding.left, padding.top, padding.right, padding.bottom)
    }
}

/** 应用当前策略的系统栏间距，向子 View 分发剩余 Insets。 */
fun ImmersiveMode.applyWindowInsets(
    insets: WindowInsetsCompat,
    applyPadding: (Insets) -> Unit,
): WindowInsetsCompat {
    val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
    if (this is ImmersiveMode.FullImmersive) {
        applyPadding(Insets.NONE)
        barsHeightCallback?.invoke(bars.top, bars.bottom)
        return insets
    }

    val top = if (isPaddingStatusBar()) bars.top else 0
    val bottom = if (isPaddingNavigationBar()) bars.bottom else 0
    applyPadding(Insets.of(bars.left, top, bars.right, bottom))
    // 按容器已避让的距离缩减所有类型的 Insets（含 IME），子级应直接使用剩余值，避免重复扣除导航栏。
    return insets.inset(bars.left, top, bars.right, bottom)
}
