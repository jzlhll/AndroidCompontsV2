package com.allan.autoclickfloat.activities.recordprojects

import androidx.navigation.fragment.findNavController
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.allan.autoclickfloat.databinding.RecordProjectOneFragmentBinding
import com.au.module_android.click.onClick
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_android.utils.gone
import com.au.module_android.utils.visible

class RecordOneProjectFragment : BindingFragment<RecordProjectOneFragmentBinding>() {
    private val viewModel by lazy { ViewModelProvider(this)[RecordOneProjectViewModel::class.java] }

    private var adapter : RecordOneProjectAdapter? = null

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        val projectName = arguments?.getString("projectName")
        val projectId = arguments?.getInt("projectId", -1)

        val isAddMode = arguments?.getBoolean("isAddMode") ?: false
        if (isAddMode) {
           // binding.toolBar.title.text = "新建方案"
            binding.descCenter.visible()
            binding.descBottom.gone()
            binding.addStepCenterBtn.visible()
            binding.deleteStepBtn.gone()
        } else {
         //   binding.toolBar.title.text = projectName ?: ""
            binding.descCenter.gone()
            binding.descBottom.visible()
            binding.addStepCenterBtn.gone()
            binding.deleteStepBtn.visible()
        }

        binding.deleteStepBtn.onClick {
            viewModel.switchDeleteMode()
        }

        viewModel.stepsData.observe(this) {
            refreshRcv(it)
        }

        binding.addStepCenterBtn.onClick {
            addStep()
        }
        if (projectId != null && projectId >= 0) {
            viewModel.loadProjectIdSteps(projectId)
        }
    }

    private fun addStep() {
        findNavController().navigate(com.allan.autoclickfloat.R.id.allAppListFragment)
    }


    private fun refreshRcv(steps:List<StepWrap>) {
        if (adapter == null) {
            binding.rcv.adapter = RecordOneProjectAdapter().also { adapter = it }
            binding.rcv.layoutManager = LinearLayoutManager(requireContext()).also { it.orientation = LinearLayoutManager.VERTICAL }
            binding.rcv.setHasFixedSize(true)
        }

        adapter?.initDatas(steps, false)
    }
}