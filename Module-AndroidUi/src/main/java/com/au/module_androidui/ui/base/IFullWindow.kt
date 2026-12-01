package com.au.module_androidui.ui.base

/**
 * @author Allan
 * @date :2025/11/14
 */
interface IFullWindow {
    /**
     * 声明页面的系统栏避让策略，Window 始终使用 Edge-to-Edge。
     * AbsActivity 统一在 android.R.id.content 通过 Insets 分发应用该策略。
     * AbsNav2Activity 对各目的地的根 View 应用窗口避让策略。
     * AbsNav2Activity 在 NavHost 直接管理的 Fragment 根 View 上应用页面策略。
     * 默认 PaddingBars；FullImmersive 页面及 Compose 自行处理安全区域。
     */
    fun immersiveMode() : ImmersiveMode
}
