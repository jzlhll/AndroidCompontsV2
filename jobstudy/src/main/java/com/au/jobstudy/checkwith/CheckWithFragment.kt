package com.au.jobstudy.checkwith

import com.au.module_androidui.ui.finishPage
import com.au.module_androidui.ui.completeFlow
import kotlinx.coroutines.launch
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.au.jobstudy.R
import com.au.jobstudy.check.AppDatabase
import com.au.jobstudy.check.CheckConsts
import com.au.jobstudy.check.bean.CompletedEntity
import com.au.jobstudy.check.bean.WorkEntity
import com.au.jobstudy.check.modes.CheckMode
import com.au.jobstudy.check.modes.MediaType
import com.au.jobstudy.checkwith.base.FirstResumeBindingFragment
import com.au.jobstudy.checkwith.parent.CheckParentPartialFragment
import com.au.jobstudy.checkwith.pic.CheckPicturePartialFragment
import com.au.jobstudy.checkwith.video.CheckVideoPartialFragment
import com.au.jobstudy.databinding.AlreadyFilesItemBinding
import com.au.jobstudy.databinding.FragmentCheckInBinding
import com.au.module_android.click.onClick
import com.au.module_android.utils.invisible
import com.au.module_android.utils.launchOnThread
import com.au.module_android.utils.launchOnUi
import com.au.module_android.utils.replaceFragment
import com.au.module_android.utils.visible
import com.au.module_android.utilsmedia.ExtensionMimeUtil
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_gson.fromGsonList
import com.au.module_gson.toGsonString
import org.koin.android.ext.android.inject
import java.io.File
import java.util.stream.Collectors

/**
 * @author au
 * @date :2023/12/29 17:04
 * @description:
 */
class CheckWithFragment : BindingFragment<FragmentCheckInBinding>() {
    override fun isAutoHideIme(): Boolean {
        return true
    }


    private val checkConsts : CheckConsts by inject()
    private val db : AppDatabase by inject()

    private lateinit var dataItem: WorkEntity
    private var completedItem: CompletedEntity? = null

    private val fromCompletedList:Boolean
        get() {
            return completedItem != null
        }

    private var mCheckMode:CheckMode? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.pageToolbar.title = "开始打卡"
        binding.pageToolbar.setNavigationOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }

        partialFragment = childFragmentManager.findFragmentById(binding.fragmentContainerView.id) as? FirstResumeBindingFragment<*>
        viewLifecycleOwner.lifecycleScope.launch {
            val work = db.getWorkDao().findWork(requireArguments().getLong("workId"))
            if (work == null) {
                finishPage()
                return@launch
            }
            dataItem = work
            completedItem = db.getCompletedDao().findCompleted(requireArguments().getLong("completedId"))
            bindWork()
        }
    }

    private fun bindWork() {
        binding.subjectText.text = dataItem.subject
        binding.descText.text = dataItem.desc
        binding.subjectColor.setBackgroundColor(Color.parseColor(dataItem.colorStr))

        binding.submitButton.onClick {
            if (!binding.submitButton.isEnabled) return@onClick
            binding.submitButton.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val newList = completedItem?.files?.fromGsonList<String>()?.toMutableList() ?: ArrayList()
                partialFragment?.getUploadFiles()?.let { it1 -> newList.addAll(it1) }
                val entity = CompletedEntity(dataItem.id, dataItem.day, dataItem.weekStartDay,
                    newList.toGsonString(), completedItem?.id ?: 0)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    checkConsts.markCompleted(entity, fromCompletedList)
                }
                completeFlow(Bundle().apply { putLong("workId", dataItem.id) })
            }
        }

        if (dataItem.checkModes.size > 1) {
            binding.checkupText.text =
                "请选择一种方式上传：" + "\n" +
                        dataItem.checkModes.map { it.desc }.stream().collect(Collectors.joining("\n"))
        } else if(dataItem.checkModes.size == 1) {
            binding.checkupText.text = dataItem.checkModes[0].desc
        }

        val isOnlyOne = dataItem.checkModes.size == 1

        dataItem.checkModes.forEach {
            when (it.mediaType) {
                MediaType.TYPE_PIC -> {
                    binding.checkUpModePicture.visible()
                    binding.checkUpModePicture.tag = it
                    binding.checkUpModePicture.onClick { v->
                        mCheckMode = v.tag as CheckMode
                        addPicPartial(v.tag as CheckMode)
                    }
                    if (isOnlyOne && partialFragment == null) {
                        addPicPartial(it)
                    }
                }
                MediaType.TYPE_VIDEO -> {
                    binding.checkupModeVideo.visible()
                    binding.checkupModeVideo.tag = it
                    binding.checkupModeVideo.onClick { v->
                        mCheckMode = v.tag as CheckMode
                        addVideoPartial(v.tag as CheckMode)
                    }
                }
                MediaType.TYPE_PARENT -> {
                    binding.checkupModeParent.visible()
                    binding.checkupModeParent.tag = it
                    binding.checkupModeParent.onClick { v->
                        mCheckMode = v.tag as CheckMode
                        addParentPartial(v.tag as CheckMode)
                    }
                }
                MediaType.TYPE_VOICE -> {
                    binding.checkupModeVoice.visible()
                    binding.checkupModeVoice.tag = it
                    binding.checkupModeVoice.onClick { v->
                        mCheckMode = v.tag as CheckMode
//                        addVoicePartial(v.tag as CheckMode)
                    }
                    if (isOnlyOne && partialFragment == null) {
//                        addVoicePartial(it)
                    }
                }
                MediaType.TYPE_BELIEVE -> {
                    mCheckMode = it
                    binding.submitButton.visible()
                }
            }
        }

        //later : 现在只有week任务才会加载
        if (fromCompletedList) {
            completedItem?.files?.fromGsonList<String>()?.let {
                alreadyFileListSet(it)
            }
        } else {
            viewLifecycleOwner.lifecycleScope.launchOnThread {
                val completed = db.getCompletedDao().queryCompletedByWorkId(dayWorkId = dataItem.id).firstOrNull()
                val files = completed?.files?.fromGsonList<String>()
                files?.let { mFiles->
                    viewLifecycleOwner.lifecycleScope.launchOnUi {
                        alreadyFileListSet(mFiles)
                    }
                }
            }
        }
    }

    private fun alreadyFileListSet(mFiles: List<String>) {
        mFiles.forEach { fileStr ->
            val file = File(fileStr)
            val mimeType = ExtensionMimeUtil.getMimeTypePath(fileStr)
            if (mimeType.contains("video")) {
                binding.alreadyFilesList.addView(AlreadyFilesItemBinding.inflate(requireActivity().layoutInflater).also {
                    it.image.setImageResource(R.drawable.ic_b_video_record)
                    it.name.text = file.name
                    it.root.onClick {
                        SeeFileFragment.showInDialog(this@CheckWithFragment, fileStr)
                    }
                }.root)
            } else if (mimeType.contains("image")) {
                binding.alreadyFilesList.addView(AlreadyFilesItemBinding.inflate(requireActivity().layoutInflater).also {
                    it.image.setImageResource(R.drawable.ic_b_picture)
                    it.name.text = file.name
                    it.root.onClick {
                        SeeFileFragment.showInDialog(this@CheckWithFragment, fileStr)
                    }
                }.root)
            } else if (mimeType.contains("audio")) {
                binding.alreadyFilesList.addView(AlreadyFilesItemBinding.inflate(requireActivity().layoutInflater).also {
                    it.image.setImageResource(R.drawable.ic_b_voice)
                    it.name.text = file.name
                    it.root.onClick {
                        SeeFileFragment.showInDialog(this@CheckWithFragment, fileStr)
                    }
                }.root)
            }
        }
    }

    private var partialFragment:FirstResumeBindingFragment<*>? = null

    private fun addPicPartial(cm:CheckMode) {
        if (partialFragment == null) {
            val f = CheckPicturePartialFragment().apply {
                checkMode = cm
            }

            partialFragment = f
            replaceFragment(binding.fragmentContainerView.id, f)
            binding.checkUpModePicture.invisible()
        }
    }

    private fun addParentPartial(cm:CheckMode) {
        val f = CheckParentPartialFragment()
        partialFragment = f
        replaceFragment(binding.fragmentContainerView.id, f)
        binding.checkupModeParent.invisible()
    }

    private fun addVideoPartial(cm:CheckMode) {
        val f = CheckVideoPartialFragment(cm.max).also {
            it.firstStartCallback = {
                it.startTake()
            }
        }
        partialFragment = f
        replaceFragment(binding.fragmentContainerView.id, f)
        binding.checkupModeVideo.invisible()
    }

    fun changeUploadIcon(show:Boolean) {
        binding.submitButton.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun showVideoBtn() {
        binding.checkupModeVideo.visible()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        partialFragment?.clearNoUsedFile()
    }
}