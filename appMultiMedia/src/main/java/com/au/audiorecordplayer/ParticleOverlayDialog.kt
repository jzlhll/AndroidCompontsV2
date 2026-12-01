package com.au.audiorecordplayer

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment

/** 全屏透明对话框，在当前业务页面上绘制粒子效果。 */
class ParticleOverlayDialog : ScreenEffectDialog(R.layout.particle_overlay)

open class ScreenEffectDialog(layout: Int = R.layout.activity_screen_effect) : DialogFragment(layout) {
    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0f)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }
}
