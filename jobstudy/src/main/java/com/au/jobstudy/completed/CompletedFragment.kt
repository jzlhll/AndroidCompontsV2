package com.au.jobstudy.completed

import com.au.module_androidui.ui.onFlowResult
import com.au.module_androidui.ui.startFlow
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import com.au.jobstudy.databinding.FragmentCompletedBinding
import com.au.jobstudy.utils.ISingleDayer
import com.au.jobstudy.utils.WeekDateUtil
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_android.utils.unsafeLazy
import org.koin.android.ext.android.get
import org.koin.androidx.viewmodel.ext.android.viewModel

class CompletedFragment : BindingFragment<FragmentCompletedBinding>() {
    private lateinit var adpater:CompletedAdapter

    private val viewModel:CompletedViewModel by viewModel(ownerProducer = {
        requireActivity()
    })

    private var loadedLastDay : Int = 0

    private var isInited = false

    private val isWeek by unsafeLazy { arguments?.getBoolean("isWeek") ?: false }




    override fun onBindingCreated(savedInstanceState: Bundle?) {
        binding.pageToolbar.title = "任务列表"
        binding.pageToolbar.setNavigationOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.rcv.layoutManager = LinearLayoutManager(requireContext())
        binding.rcv.adapter = CompletedAdapter(itemClick = { bean->
            startFlow(com.au.jobstudy.R.id.checkFlow, "checkResult", Bundle().apply {
                putLong("workId", bean.workEntity.id)
                putLong("completedId", bean.completedEntity?.id ?: 0L)
            })
        }).also {
            adpater = it
            it.loadMoreAction = {
                if (!isWeek) {
                    viewModel.fetch(getNewDays(loadedLastDay))
                } else {
                    viewModel.fetchWeek(getWeeks(loadedLastDay))
                }
            }
        }

        viewModel.completedBeans.observe(viewLifecycleOwner) {
            binding.loading.hide()
            val isEmpty = it.isEmpty()
            if (!isInited) {
                adpater.initDatas(it, true)
                isInited = true
            } else {
                if (!isEmpty) {
                    adpater.appendDatas(it, true)
                } else {
                    adpater.setNoMore()
                }
            }
        }

        val dayer = get<ISingleDayer>()
        if (!isWeek) {
            val days = getNewDays(dayer.currentDay)
            viewModel.fetch(days)

        } else {
            val weeks = getWeeks(dayer.weekStartDay)
            viewModel.fetchWeek(weeks)
        }

    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        onFlowResult("checkResult") { result ->
            val workId = result.getLong("workId")
            val item = adpater.datas.filterIsInstance<CompletedBean>().firstOrNull { it.workEntity.id == workId }
            if (item != null) viewModel.updateABean(item) {
                val index = adpater.datas.indexOf(item)
                if (index >= 0) adpater.notifyItemChanged(index)
            }
        }
    }

    private fun getWeeks(weekStartDay:Int) : IntArray {
        val lastWeek = WeekDateUtil.lastWeekStartDay(weekStartDay)
        loadedLastDay = WeekDateUtil.lastWeekStartDay(lastWeek)
        return intArrayOf(weekStartDay, lastWeek)
    }

    private fun getNewDays(day:Int) : IntArray {
        val yesterday = WeekDateUtil.getYesterday(day)
        val yesterday2 = WeekDateUtil.getYesterday(yesterday)
        val yesterday3 = WeekDateUtil.getYesterday(yesterday2)
        loadedLastDay = WeekDateUtil.getYesterday(yesterday3)
        return intArrayOf(day, yesterday, yesterday2, yesterday3)
    }
}