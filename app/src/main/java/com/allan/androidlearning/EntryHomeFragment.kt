package com.allan.androidlearning

import kotlin.time.Duration.Companion.milliseconds
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.FragmentNavigator
import com.au.module_androidui.ui.bindings.BindingFragment
import android.os.Bundle
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.allan.androidlearning.databinding.ActivityEntryBinding
import com.au.module_android.click.onClick
import com.au.module_android.utils.ViewBackgroundBuilder
import com.au.module_android.utils.dp
import com.au.module_androidui.widget.CustomButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.core.graphics.toColorInt
import com.au.module_android.isNightMode
import com.au.module_nested.smartrefresher.setSimpleLoadingHeader

class EntryHomeFragment : BindingFragment<ActivityEntryBinding>() {
    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.refreshLayout.apply {
            setSimpleLoadingHeader()
            setEnableLoadMore(false)
        }

        val entry = EntryList()
        val entryList = entry.getEntryList().toMutableList()
        entryList.also {
            it.forEach { item ->
                val fragmentClass = item.first
                val entryData = item.second

                val btn = CustomButton(requireContext())
                btn.setPadding(8.dp, 4.dp, 8.dp, 4.dp)
                val bgBuilder = ViewBackgroundBuilder()
                if (entryData.backgroundColor.isNotEmpty()) {
                    bgBuilder.setBackground(entryData.backgroundColor.toColorInt())
                } else {
                    val isDark = requireContext().isNightMode()
                    bgBuilder.setBackground(if (isDark) "#333333".toColorInt() else "#eeeeee".toColorInt())
                }
                bgBuilder.setCornerRadius(6f.dp)

                btn.background = bgBuilder.build()
                btn.text = entryData.customName.ifEmpty { fragmentClass.simpleName.replace("Fragment", "") }
                if (entryData.textColor.isNotEmpty()) {
                    btn.setTextColor(entryData.textColor.toColorInt())
                }
                btn.onClick {
                    openDemo(fragmentClass)
                }
                binding.buttonsHost.addView(btn, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }

            val handle = findNavController().getBackStackEntry(R.id.entryHomeFragment).savedStateHandle
            if (handle.get<Boolean>("autoEntered") != true) entry.getAutoEnterClass()?.let { cls ->
                handle["autoEntered"] = true
                viewLifecycleOwner.lifecycleScope.launch {
                    delay(500.milliseconds)
                    if (isResumed) openDemo(cls)
                }
            }
        }

    }

    private fun openDemo(page: Class<out androidx.fragment.app.Fragment>) {
        val controller = findNavController()
        val destination = controller.graph.filterIsInstance<FragmentNavigator.Destination>()
            .first { it.className == page.name }
        controller.navigate(destination.id)
    }
}
