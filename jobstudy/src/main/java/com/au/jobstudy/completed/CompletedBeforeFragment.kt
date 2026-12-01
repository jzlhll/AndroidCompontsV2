package com.au.jobstudy.completed

import androidx.navigation.fragment.findNavController
import android.os.Bundle
import com.au.jobstudy.databinding.FragmentCompletedBeforeBinding
import com.au.module_android.click.onClick
import com.au.module_androidui.ui.bindings.BindingFragment

class CompletedBeforeFragment : BindingFragment<FragmentCompletedBeforeBinding>() {
    override fun onBindingCreated(savedInstanceState: Bundle?) {
        binding.weekBtn.onClick {
            findNavController().navigate(com.au.jobstudy.R.id.completedFragment, Bundle().also { it.putBoolean("isWeek", true) })
        }

        binding.dayButton.onClick {
            findNavController().navigate(com.au.jobstudy.R.id.completedFragment, Bundle().also { it.putBoolean("isWeek", false) })
        }
    }
}