package com.au.module_androidui.ui

import android.app.Activity
import com.au.module_android.utils.getScreenFullSize
import com.au.module_android.utils.hasLargeDisplay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 使用完整窗口高度计算居中列，键盘引起的布局缩小不参与计算。 */
internal fun Activity.pageColumnWidth(): Int {
    val (width, height) = getScreenFullSize()
    if (width <= height && !hasLargeDisplay()) return width
    val floor = (390 * resources.displayMetrics.density).roundToInt()
    return min(width, max((height * 9.0 / 16).roundToInt(), floor))
}