package com.allan.androidlearning.activities2

import androidx.navigation.fragment.findNavController
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import com.allan.classnameanno.EntryFrgName
import com.au.module_android.click.onClick
import com.au.module_android.utils.dp
import com.au.module_androidui.ui.views.ViewFragment

@EntryFrgName
class AnimActivityTestFragment : ViewFragment() {
    override fun onUiCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            addView(Button(requireContext()).also {
                it.text = "Jump to test2"
                it.textSize = 24f
                it.width = 200.dp
                it.height = 54.dp
                it.onClick {
                    findNavController().navigate(com.allan.androidlearning.R.id.animActivityTest2Fragment, null,
                    androidx.navigation.NavOptions.Builder().setEnterAnim(com.au.module_androidui.R.anim.dialog_bottom_in)
                        .setPopExitAnim(com.au.module_androidui.R.anim.dialog_bottom_out).build())
                }
            })
        }
    }
}