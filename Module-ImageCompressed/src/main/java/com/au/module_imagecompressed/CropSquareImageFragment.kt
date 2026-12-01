package com.au.module_imagecompressed

import androidx.activity.addCallback
import com.au.module_androidui.ui.completeFlow
import com.au.module_androidui.ui.startFlow
import androidx.fragment.app.Fragment
import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.core.net.toUri
import androidx.core.view.updatePadding
import com.au.module_android.Globals
import com.au.module_android.click.onClick
import com.au.module_android.log.logdNoFile
import com.au.module_androidui.ui.base.ImmersiveMode
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_imagecompressed.databinding.CropSquareLayoutBinding
import com.yalantis.ucrop.UCrop
import com.yalantis.ucrop.UCrop.EXTRA_OUTPUT_URI
import com.yalantis.ucrop.UCropActivity
import com.yalantis.ucrop.UCropFragment
import com.yalantis.ucrop.UCropFragmentCallback
import java.io.File

/**
 * 方形图片裁剪页。
 */
class CropSquareImageFragment : BindingFragment<CropSquareLayoutBinding>(), UCropFragmentCallback {
    companion object {
        /**
         * 裁剪缓存目录名。
         */
        const val DIR_CROP = "ucrop"

        /**
         * 裁剪结果 Uri 的 Intent key。
         */
        const val RESULT_KEY_CROPPED_IMAGE = EXTRA_OUTPUT_URI

        /**
         * 裁剪成功结果码。
         */
        const val RESULT_OK = Activity.RESULT_OK

        /**
         * 裁剪失败结果码。
         */
        const val RESULT_ERROR = UCrop.RESULT_ERROR

        private const val KEY_SRC_URI = "srcUri"

        /**
         * 启动方形图片裁剪流程并向发起页回传结果。
         */
        fun startCropForResult(caller: Fragment, srcUri: Uri, resultKey: String) {
            caller.startFlow(R.id.cropSquareFlow, resultKey, Bundle().apply {
                putString("srcUri", srcUri.toString())
            })
        }
    }

    private var uCropFragment: UCropFragment? = null

    override fun immersiveMode(): ImmersiveMode {
        return ImmersiveMode.FullImmersive { statusBarHeight, _ ->
            binding.root.updatePadding(top = statusBarHeight)
        }
    }

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) { cancelCrop() }
        binding.cancelTv.onClick {
            cancelCrop()
        }
        binding.usePhotoTv.onClick {
            uCropFragment?.cropAndSaveImage()
        }

        binding.fcvHost.post {
            binding.fcvHost.layoutParams = binding.fcvHost.layoutParams.also {
                it.height = binding.fcvHost.width
            }
            replaceUcropFragment()
        }
    }

    private fun replaceUcropFragment() {
        val dir = File(Globals.goodCacheDir, DIR_CROP)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val destFile = File(dir, "tmp" + System.currentTimeMillis() + ".jpg")
        if (!destFile.exists()) {
            destFile.createNewFile()
        }
        val destUri = Uri.fromFile(destFile)
        val srcUri = requireArguments().getString(KEY_SRC_URI)!!
        val uCrop = UCrop.of(
            srcUri.toUri(),
            destUri,
            arrayListOf(srcUri)
        )
        uCrop.withOptions(UCrop.Options().also {
            it.withAspectRatio(1f, 1f)
            it.setHideBottomControls(true)
            it.setCompressionQuality(85)
            it.setShowCropFrame(false)
            it.setShowCropGrid(false)
            it.isCropDragSmoothToCenter(false)
            it.isDragCropImages(true)
            it.setAllowedGestures(UCropActivity.SCALE, UCropActivity.NONE, UCropActivity.SCALE)
            it.setRootViewBackgroundColor(Color.BLACK)
        })
        val uCropFragment = uCrop.fragment
        this.uCropFragment = uCropFragment
        childFragmentManager.beginTransaction()
            .replace(binding.fcv.id, uCropFragment)
            .commitNow()
        // uCrop 默认留 16dp 内边距，这里让裁剪区域贴满外层 20dp 方形框。
        uCropFragment.view?.findViewById<View>(com.yalantis.ucrop.R.id.image_view_crop)?.setPadding(0, 0, 0, 0)
        uCropFragment.view?.findViewById<View>(com.yalantis.ucrop.R.id.view_overlay)?.setPadding(0, 0, 0, 0)
    }

    override fun loadingProgress(showLoader: Boolean) {
        logdNoFile { "loading progress $showLoader" }
    }

    private fun cancelCrop() {
        completeFlow(Bundle().apply { putInt("resultCode", android.app.Activity.RESULT_CANCELED) })
    }

    override fun onCropFinish(result: UCropFragment.UCropResult) {
        logdNoFile { "on crop finish ${result.mResultCode} ${result.mResultData}" }
        completeFlow(Bundle().apply {
            putInt("resultCode", if (result.mResultCode == UCrop.RESULT_ERROR) RESULT_ERROR else RESULT_OK)
            putAll(result.mResultData?.extras ?: Bundle.EMPTY)
        })
    }
}
