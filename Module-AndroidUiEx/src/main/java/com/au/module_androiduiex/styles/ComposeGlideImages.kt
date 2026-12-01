package com.au.module_androiduiex.styles

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 返回用于将 Compose 图像转换为灰度的颜色滤镜。
 */
fun grayscaleColorFilter(): ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f) },
)

/**
 * 使用 Glide 加载固定宽高圆角图片。
 */
@Composable
fun GlideRoundedImage(
    model: Any?,
    contentDescription: String?,
    width: Dp,
    height: Dp = width,
    cornerRadius: Dp = 0.dp,
    modifier: Modifier = Modifier,
    @DrawableRes placeholderResId: Int? = null,
    @DrawableRes errorResId: Int? = placeholderResId,
    diskCacheStrategy: DiskCacheStrategy = DiskCacheStrategy.AUTOMATIC,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: ColorFilter? = null,
    logicalImageKey: Any? = model,
    requestKey: Any? = null,
    requestWidth: Dp = width,
    requestHeight: Dp = height,
    onHasImageChanged: ((Boolean) -> Unit)? = null,
    onResourceReady: ((Drawable) -> Unit)? = null,
    onResourceFailed: (() -> Unit)? = null,
    onResourceCleared: ((Drawable?) -> Unit)? = null,
    canDisplayResource: ((Drawable) -> Boolean)? = null,
    clearFailedRequest: Boolean = false,
    requestBuilderTransform: ((RequestBuilder<Drawable>) -> RequestBuilder<Drawable>)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val requestManager = remember(context) { Glide.with(context) }
    val widthPx = with(LocalDensity.current) { requestWidth.roundToPx() }
    val heightPx = with(LocalDensity.current) { requestHeight.roundToPx() }
    val state = remember(logicalImageKey) { GlideRoundedImageState() }
    val currentRequestBuilderTransform by rememberUpdatedState(requestBuilderTransform)
    val currentOnResourceReady by rememberUpdatedState(onResourceReady)
    val currentOnResourceFailed by rememberUpdatedState(onResourceFailed)
    val currentOnResourceCleared by rememberUpdatedState(onResourceCleared)
    val currentCanDisplayResource by rememberUpdatedState(canDisplayResource)

    val displayedResource = if (model == null) null else state.displayedResource
    SideEffect { onHasImageChanged?.invoke(displayedResource != null) }
    val displayedTarget = displayedResource?.target
    LaunchedEffect(displayedResource) {
        if (displayedTarget != null) {
            withFrameNanos { }
            currentOnResourceReady?.invoke(requireNotNull(displayedResource).drawable)
        }
    }
    DisposableEffect(displayedTarget, requestManager) {
        onDispose {
            displayedTarget?.let(requestManager::clear)
        }
    }
    DisposableEffect(state, requestManager) {
        onDispose {
            state.displayedResource?.target?.let(requestManager::clear)
        }
    }

    DisposableEffect(
        state,
        model,
        requestKey,
        widthPx,
        heightPx,
        diskCacheStrategy,
        contentScale,
        clearFailedRequest,
        requestManager,
    ) {
        if (model == null) {
            onDispose {}
        } else {
            state.activeTarget?.let(requestManager::clear)
            val target = object : CustomTarget<Drawable>() {
                override fun onResourceReady(
                    resource: Drawable,
                    transition: Transition<in Drawable>?,
                ) {
                    if (state.activeTarget !== this) return
                    if (currentCanDisplayResource?.invoke(resource) == false) {
                        val rejectedTarget = this
                        // 等 Glide 结束当前回调后释放被拒绝的最终资源，不打断仍在升级的过渡图。
                        scope.launch(Dispatchers.Main) {
                            if (rejectedTarget.request?.isComplete == true && state.displayedResource?.target !== rejectedTarget) {
                                requestManager.clear(rejectedTarget)
                            }
                        }
                        return
                    }
                    val previous = state.displayedResource
                    // 同一 Target 升级图片时通知外部解除旧图引用，资源释放仍由 Glide 管理。
                    if (previous != null && previous.target === this && previous.drawable !== resource) {
                        currentOnResourceCleared?.invoke(previous.drawable)
                    }
                    state.displayedResource = DisplayedGlideResource(resource, this)
                    state.failed = false
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    if (state.activeTarget !== this) return
                    if (clearFailedRequest && state.displayedResource?.target !== this) {
                        // 等 Glide 完成失败回调再清理，避免连接恢复时重启此请求。
                        val failedTarget = this
                        scope.launch(Dispatchers.Main) {
                            if (state.activeTarget === failedTarget &&
                                state.displayedResource?.target !== failedTarget &&
                                failedTarget.request?.isRunning != true
                            ) {
                                requestManager.clear(failedTarget)
                            }
                        }
                    }
                    if (state.displayedResource == null) {
                        state.failed = true
                    }
                    currentOnResourceFailed?.invoke()
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    val clearedDrawable = if (state.displayedResource?.target === this) {
                        state.displayedResource?.drawable
                    } else {
                        null
                    }
                    if (state.displayedResource?.target === this) {
                        state.displayedResource = null
                    }
                    currentOnResourceCleared?.invoke(clearedDrawable)
                }
            }
            state.activeTarget = target
            val scaleBuilder = when (contentScale) {
                ContentScale.Crop -> requestManager.load(model).optionalCenterCrop()
                ContentScale.Inside,
                ContentScale.Fit -> requestManager.load(model).optionalCenterInside()
                else -> requestManager.load(model)
            }
            val builder = scaleBuilder
                .diskCacheStrategy(diskCacheStrategy)
                .override(widthPx, heightPx)
            val transformedBuilder = currentRequestBuilderTransform?.invoke(builder) ?: builder
            val requestJob = scope.launch(Dispatchers.Main.immediate) {
                transformedBuilder.into(target)
            }

            onDispose {
                requestJob.cancel()
                if (state.activeTarget === target) {
                    state.activeTarget = null
                }
                // 在途请求也可能已经显示缩略图，持有到替代图片就绪或组件销毁。
                if (state.displayedResource?.target !== target) {
                    requestManager.clear(target)
                }
            }
        }
    }

    val fallbackResId = if (model != null && state.failed) errorResId ?: placeholderResId else placeholderResId
    val fallbackDrawable = fallbackResId?.let { resId ->
        remember(context, resId) { ContextCompat.getDrawable(context, resId) }
    }
    var imageModifier = modifier.size(width = width, height = height)
    if (cornerRadius > 0.dp) {
        imageModifier = imageModifier.clip(RoundedCornerShape(cornerRadius))
    }
    Image(
        painter = rememberDrawablePainter(displayedResource?.drawable ?: fallbackDrawable),
        contentDescription = contentDescription,
        modifier = imageModifier,
        contentScale = contentScale,
        colorFilter = colorFilter,
    )
}

private data class DisplayedGlideResource(
    val drawable: Drawable,
    val target: CustomTarget<Drawable>,
)

private class GlideRoundedImageState {
    var displayedResource by mutableStateOf<DisplayedGlideResource?>(null)
    var failed by mutableStateOf(false)
    // 请求归属保留到 DisposableEffect 结束，允许 Glide 暂停或失败后复用同一 Target。
    var activeTarget: CustomTarget<Drawable>? = null
}
