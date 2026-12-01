package com.allan.androidlearning.activities

import androidx.navigation.fragment.findNavController
import android.os.Bundle
import com.allan.androidlearning.databinding.FragmentFontTestBinding
import com.allan.classnameanno.EntryFrgName
import com.au.module_android.Globals
import com.au.module_android.click.onClick
import com.au.module_android.log.logd
import com.au.module_android.utilthread.UIStepExecutor
import com.au.module_androidui.ui.bindings.BindingFragment

@EntryFrgName
class FontTestFragment : BindingFragment<FragmentFontTestBinding>() {
    var index = 0

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        binding.jumpBtn.onClick {
            findNavController().navigate(com.allan.androidlearning.R.id.activityJumpFragment, null,
                    androidx.navigation.NavOptions.Builder().setEnterAnim(com.au.module_androidui.R.anim.dialog_bottom_in_p)
                        .setPopExitAnim(com.au.module_androidui.R.anim.dialog_bottom_out_p).build())
        }

        logd { "alland onCreate1" }
//        while(index++ <= 199999) {
//            binding.text.text = "changed: $index"
//        }
        logd { "alland onCreate2" }

        UIStepExecutor(Globals.mainHandler, {
            while(index++ <= 20000) {
                binding.text.text = "changed: $index"
            }
        }, {
            while(index++ <= 40000) {
                binding.text.text = "changed: $index"
            }
        }, {
            while(index++ <= 60000) {
                binding.text.text = "changed: $index"
            }
        }, {
            while(index++ <= 80000) {
                binding.text.text = "changed: $index"
            }
        }).start()
    }

    override fun onResume() {
        super.onResume()
        logd { "alland onResume!!" }
    }
}