package com.allan.mydroid.views.files

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.allan.mydroid.R
import com.allan.mydroid.beansinner.FROM_PICKER
import com.allan.mydroid.beansinner.FROM_SHARE_IN
import com.allan.mydroid.databinding.FragmentFileManagerBinding
import com.allan.mydroid.views.receiver.ReceiveFromH5FileListFragment
import com.au.module_android.click.onClick
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_androidui.ui.views.YourToolbarInfo
import com.google.android.material.tabs.TabLayoutMediator

/** 首页文件管理入口，按接收和导入来源展示本机记录。 */
class FileManagerFragment : BindingFragment<FragmentFileManagerBinding>() {
    override var customBackActionEnable = false
    private var tabMediator: TabLayoutMediator? = null

    override fun toolbarInfo() = YourToolbarInfo.Defaults(getString(R.string.file_manager))

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        realRoot?.setBackgroundResource(com.au.module_androidcolor.R.color.windowBackground)
        toolbar?.normalBinding?.backIcon?.onClick { findNavController().navigateUp() }
        val titles = listOf(R.string.files_received, R.string.file_references, R.string.share_in)
        binding.filePager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = titles.size
            override fun createFragment(position: Int): Fragment = when (position) {
                0 -> ReceiveFromH5FileListFragment()
                1 -> ImportedFilesFragment.forSource(FROM_PICKER)
                2 -> ImportedFilesFragment.forSource(FROM_SHARE_IN)
                else -> error("Unknown file tab: $position")
            }
        }
        tabMediator = TabLayoutMediator(binding.fileTabs, binding.filePager) { tab, position ->
            tab.setText(titles[position])
        }.also { it.attach() }
    }

    override fun onDestroyView() {
        tabMediator?.detach()
        tabMediator = null
        binding.filePager.adapter = null
        super.onDestroyView()
    }
}
