package com.allan.androidlearning.activities

import com.au.module_androidui.ui.onFlowResult
import android.net.Uri
import android.os.Bundle
import com.allan.androidlearning.databinding.FragmentCropEntryBinding
import com.allan.classnameanno.EntryFrgName
import com.au.module_android.click.onClick
import com.au.module_android.glide.glideSetAnyAsCircleCrop
import com.au.module_android.log.logd
import com.au.module_imagecompressed.CropCircleImageFragment
import com.au.module_imagecompressed.pickForResult
import com.au.module_nested.fragments.AbsNestedIndicatorFragment
import com.au.module_simplepermission.PickerType
import java.io.File

/**
 * @author allan
 * @date :2024/10/15 11:28
 * @description:
 */
@EntryFrgName
class CropEntryFragment : AbsNestedIndicatorFragment<Void, FragmentCropEntryBinding>() {
    private val photoPickResult = pickForResult()

    override fun isContentViewMergeXml(): Boolean {
        return true
    }

    override fun isFakeRefresh(): Boolean {
        return false
    }


    override fun onBindingCreated(savedInstanceState: Bundle?) {
        super.onBindingCreated(savedInstanceState)
        contentBinding.button.onClick {
            photoPickResult.launchByAll(PickerType.IMAGE, null) { uriList ->
                val uri = uriList.firstOrNull() ?: return@launchByAll
                logd { "uri $uri" }
                CropCircleImageFragment.startCropForResult(this, uri, "circleCrop")
            }
        }
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        onFlowResult("circleCrop") { result ->
            if (result.getInt("resultCode") == CropCircleImageFragment.RESULT_OK) {
                val uri = androidx.core.os.BundleCompat.getParcelable(result, CropCircleImageFragment.RESULT_KEY_CROPPED_IMAGE, Uri::class.java)
                uri?.path?.let { contentBinding.avatarImage.glideSetAnyAsCircleCrop(File(it)) }
            }
        }
    }

    override fun onRefreshAction(): () -> Unit {
        TODO("Not yet implemented")
    }
}