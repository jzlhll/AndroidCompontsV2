package com.allan.androidlearning.androidui.shadow

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.allan.androidlearning.R
import com.allan.androidlearning.databinding.AuDebugShadowImageSamplesBinding
import com.allan.androidlearning.databinding.FragmentAuDebugXmlShadowBinding
import com.allan.classnameanno.EntryFrgName
import com.au.module_android.click.onClick
import com.au.module_android.log.logEx
import com.au.module_androidui.ui.base.ImmersiveMode
import com.au.module_androidui.ui.bindings.BindingFragment
import com.au.module_androidui.ui.finishPage
import com.au.module_androidui.widget.LiquidGlassView
import com.au.module_imagecompressed.pickForResult
import com.au.module_simplepermission.PickerType
import eightbitlab.com.blurview.BlurView3Util
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@EntryFrgName(customName = "Au Debug XML Shadow")
class AuDebugXmlShadowFragment : BindingFragment<FragmentAuDebugXmlShadowBinding>() {
    private val photoPickerResult = pickForResult()

    override fun immersiveMode(): ImmersiveMode {
        return ImmersiveMode.FullImmersive callback@{ statusBarHeight, navBarHeight ->
            if (!isAdded || !isBindingInit()) return@callback
            binding.root.updatePadding(top = statusBarHeight, bottom = navBarHeight)
        }
    }

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        binding.backBtn.onClick {
            finishPage()
        }
        val circleOutline = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        binding.blurSamples.circleBlurHost.outlineProvider = circleOutline
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            with(binding.liquidGlassSamples) {
                circleBlurHost.outlineProvider = circleOutline
                for (host in backdropBlurViews) {
                    for (label in host.children.filterIsInstance<TextView>()) {
                        label.setTextColor(Color.WHITE)
                        label.setTypeface(label.typeface, Typeface.BOLD)
                    }
                }
                backdropTitleTv.setText(R.string.xml_liquid_glass_backdrop)
                circleBlurTitleTv.setText(R.string.xml_liquid_glass_circle)
                root.visibility = View.VISIBLE
            }
        }
        photoPickerResult.launchByAll(PickerType.IMAGE, null) { uris ->
            uris.firstOrNull()?.let(::loadImage)
        }
    }

    private fun loadImage(imageUri: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val photo = try {
                loadAuDebugShadowPhoto(context, imageUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logEx(throwable = e) { "Load Au debug XML shadow image failed" }
                null
            } ?: return@launch

            if (!isAdded || !viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@launch
            }
            val image = photo.image
            binding.centeredImage.setImageBitmap(image)
            binding.offsetImage.setImageBitmap(image)
            with(binding.blurSamples) {
                backdropImage.setImageBitmap(image)
                circleBlurSourceImage.setImageBitmap(image)
                configureBlurViews()
            }
            val regularBackdrop = photo.regularBackdrop
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && regularBackdrop != null) {
                with(binding.liquidGlassSamples) {
                    backdropImage.setImageBitmap(image)
                    circleBlurSourceImage.setImageBitmap(image)
                    for (host in backdropBlurViews) {
                        addGlass(host, backdropImage, regularBackdrop, 16f)
                    }
                    addGlass(circleBlurView, circleBlurSourceImage, regularBackdrop, 44f)
                }
            }
            binding.contentHost.visibility = View.VISIBLE
        }
    }

    private val AuDebugShadowImageSamplesBinding.backdropBlurViews
        get() = listOf(
            backdropTopStartBlurView,
            backdropTopEndBlurView,
            backdropCenterEndBlurView,
            backdropBottomStartBlurView,
            backdropBottomEndBlurView,
        )

    private fun AuDebugShadowImageSamplesBinding.configureBlurViews() {
        val backdropOverlay = Color.argb(0xCC, 0xFF, 0xFF, 0xFF)
        val density = resources.displayMetrics.density
        backdropBlurViews.forEach { blurView ->
            BlurView3Util(blurView, 16, 16f * density).setBlurWithOverlayNoNoise(
                backdropBlurTarget,
                backdropOverlay,
                Color.TRANSPARENT,
            )
        }
        BlurView3Util(circleBlurView, 44, 4f * density).setBlurWithOverlayNoNoise(
            circleBlurTarget,
            Color.argb(0x80, 0xD9, 0xD9, 0xD9),
            Color.TRANSPARENT,
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun addGlass(host: FrameLayout, source: ImageView, regularBackdrop: Bitmap, radiusDp: Float) {
        val glass = host.getChildAt(0) as? LiquidGlassView ?: LiquidGlassView(host.context).also {
            host.addView(it, 0)
        }
        glass.setBackdropImage(source, radiusDp * resources.displayMetrics.density, regularBackdrop)
    }
}
