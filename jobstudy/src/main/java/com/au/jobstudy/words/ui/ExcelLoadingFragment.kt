package com.au.jobstudy.words.ui

import androidx.navigation.fragment.findNavController
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.au.jobstudy.databinding.FragmentLoadingBinding
import com.au.module_android.log.logdNoFile
import com.au.module_androidui.ui.bindings.BindingFragment
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * 导入Excel数据的加载页面
 */
class ExcelLoadingFragment : BindingFragment<FragmentLoadingBinding>() {
    private val viewModel : LoadingViewModel by viewModel()

//    private val loadingTest : LoadingTest by inject()

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        logdNoFile { "loadingTest ExcelLoadingFragment 11" }
//        loadingTest.add()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.overFlow.collect {
                    findNavController().navigate(com.au.jobstudy.R.id.englishCheckFragment, null,
                        androidx.navigation.NavOptions.Builder().setPopUpTo(com.au.jobstudy.R.id.excelLoadingFragment, true).build())
                }
            }
        }

        binding.loadingText.post {
            viewModel.checkAndImportExcel()
        }
    }
}