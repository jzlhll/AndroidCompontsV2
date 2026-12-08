package com.au.jobstudy

import android.os.Bundle
import android.view.View
import com.au.jobstudy.check.NameList
import com.au.jobstudy.databinding.FragmentMainMineBinding
import com.au.module_androidui.ui.bindings.BindingFragment
import org.koin.android.ext.android.get


class MainMineFragment : BindingFragment<FragmentMainMineBinding>() {
    private val androidSdkMapping: AndroidSdkMapping = get()

    private var clickDebugCount = 0

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.name.text = NameList.NAMES_JIANG_TJ
        val appName = getString(R.string.app_name)
        val system = androidSdkMapping.currentVersionStr
        val name = "$appName${BuildConfig.VERSION_NAME} - versionCode:${BuildConfig.VERSION_CODE}\n$system"
        binding.logoText.text = name
    }
}