package com.au.module_androiduiex.styles

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.au.module_androidui.widget.LiquidGlassPhotoEffect
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 在指定显示尺寸内绘制图片的沉浸式模糊背景，默认模糊半径为 24dp。
 * [imageContent] 负责加载并铺满背景，使用传入的低分辨率请求尺寸和变换，避免另行解码高清背景。
 */
@Composable
fun ComposeImmersiveImageBackground(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 24.dp,
    contentAlpha: Float = 1f,
    imageContent: @Composable (requestWidth: Dp, requestHeight: Dp, transformation: BitmapTransformation) -> Unit,
) {
    val arrayPool = Glide.get(LocalContext.current).arrayPool
    val blurRadiusPx = with(LocalDensity.current) { blurRadius.roundToPx() }
    val transformation = remember(blurRadiusPx, arrayPool) {
        ImageBackgroundBlurTransformation(blurRadiusPx, arrayPool)
    }
    Box(modifier = modifier.size(width, height).clipToBounds().alpha(contentAlpha)) {
        key(transformation) {
            imageContent(
                width / IMAGE_BACKGROUND_BLUR_DOWNSAMPLE,
                height / IMAGE_BACKGROUND_BLUR_DOWNSAMPLE,
                transformation,
            )
        }
    }
}

/** 对应 XML StyleI8oShadowWhiteBlock 的 Compose 阴影白底块。 */
@Composable
fun Modifier.composeShadowWhiteBlock(
    cornerRadius: Dp = 16.dp,
    strokeWidth: Dp = 1.dp,
    shadowColor: Color = ComposeColors.ShadowDefault,
    shadowBlurRadius: Dp = 32.dp,
    shadowSpread: Dp = 1.dp,
    backgroundColor: Color = ComposeColors.WhiteBlockBackground,
    strokeColor: Color = Color.White,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return composeWhiteBlockFrame(
        shape = shape,
        cornerRadius = cornerRadius,
        strokeWidth = strokeWidth,
        shadowColor = shadowColor,
        shadowBlurRadius = shadowBlurRadius,
        shadowSpread = shadowSpread,
        strokeColor = strokeColor,
        bodyModifier = Modifier.background(backgroundColor, shape),
    )
}

/** 绘制无偏移的模糊阴影；[shape] 默认使用 [cornerRadius] 定义的圆角。 */
fun Modifier.composeCenteredBlurShadow(
    cornerRadius: Dp = 24.dp,
    shadowColor: Color = Color(0x14000000),
    blurRadius: Dp = 32.dp,
    shadowSpread: Dp = 0.dp,
    shadowInset: Dp = 0.dp,
    shape: CornerBasedShape = RoundedCornerShape(cornerRadius),
): Modifier {
    return composeOffsetBlurShadow(
        cornerRadius = cornerRadius,
        shadowColor = shadowColor,
        blurRadius = blurRadius,
        shadowSpread = shadowSpread,
        shadowInset = shadowInset,
        shape = shape,
    )
}

/** 绘制可配置偏移、扩散与模糊半径的阴影；[shape] 默认使用 [cornerRadius] 定义的圆角。 */
fun Modifier.composeOffsetBlurShadow(
    cornerRadius: Dp = 24.dp,
    shadowColor: Color = ComposeColors.RoundedCardShadow,
    blurRadius: Dp = 10.dp,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 12.dp,
    shadowSpread: Dp = 0.dp,
    shadowInset: Dp = 0.dp,
    shape: CornerBasedShape = RoundedCornerShape(cornerRadius),
): Modifier {
    return drawWithCache {
        val blurPx = blurRadius.toPx()
        val offsetXPx = offsetX.toPx()
        val offsetYPx = offsetY.toPx()
        val spreadPx = shadowSpread.toPx()
        val insetPx = shadowInset.toPx()
        val shadowSize = Size(
            max(size.width + 2 * (spreadPx - insetPx), 0f),
            max(size.height + 2 * (spreadPx - insetPx), 0f),
        )
        val shadowPath = Path().apply {
            addOutline(shape.createOutline(shadowSize, layoutDirection, this@drawWithCache))
            translate(Offset(offsetXPx + insetPx - spreadPx, offsetYPx + insetPx - spreadPx))
        }.asAndroidPath()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = shadowColor.toArgb()
            if (blurPx > 0f) {
                maskFilter = android.graphics.BlurMaskFilter(
                    blurPx,
                    android.graphics.BlurMaskFilter.Blur.NORMAL,
                )
            }
        }

        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawPath(shadowPath, paint)
            }
        }
    }
}

/**
 * 绘制调用方提供的内容，并在其上叠加渐变模糊层与颜色渐变层。
 *
 * [gradientStart] 与 [gradientEnd] 使用相对于组件宽高的比例坐标，模糊从 0dp 过渡到 [blurRadius]。
 */
@Composable
fun ComposeProgressiveBlurLayer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    blurRadius: Dp = 8.dp,
    gradientStart: Offset = Offset(0.5f, 0.72f),
    gradientEnd: Offset = Offset(0.5f, 1f),
    gradientStartColor: Color = ComposeColors.DarkOverlay.copy(alpha = 0f),
    gradientEndColor: Color = ComposeColors.DarkOverlay.copy(alpha = 0.75f),
    content: @Composable BoxScope.() -> Unit,
) {
    val blurRadiusPx = with(LocalDensity.current) { blurRadius.toPx() }
    val blurEffect = remember(blurRadiusPx) {
        BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
    }
    val sourceLayer = rememberGraphicsLayer()
    val blurredLayer = rememberGraphicsLayer()

    SideEffect {
        blurredLayer.renderEffect = if (blurEffect.isSupported()) blurEffect else null
    }

    Box(
        modifier = modifier.clip(shape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    sourceLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    blurredLayer.record(size = sourceLayer.size) {
                        drawLayer(sourceLayer)
                    }
                    drawLayer(sourceLayer)
                },
            content = content,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .composeProgressiveBlurOverlay(
                    blurredLayer = blurredLayer,
                    gradientStart = gradientStart,
                    gradientEnd = gradientEnd,
                    gradientStartColor = gradientStartColor,
                    gradientEndColor = gradientEndColor,
                ),
        )
    }
}

private fun Modifier.composeProgressiveBlurOverlay(
    blurredLayer: GraphicsLayer,
    gradientStart: Offset,
    gradientEnd: Offset,
    gradientStartColor: Color,
    gradientEndColor: Color,
): Modifier {
    return graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache {
        val start = gradientStart.toPixelOffset(size.width, size.height)
        val end = gradientEnd.toPixelOffset(size.width, size.height)
        val blurAlphaMask = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White),
            start = start,
            end = end,
        )
        val overlay = Brush.linearGradient(
            colors = listOf(gradientStartColor, gradientEndColor),
            start = start,
            end = end,
        )
        onDrawBehind {
            if (blurredLayer.size.width > 0 && blurredLayer.size.height > 0) {
                drawLayer(blurredLayer)
            }
            // DstIn 仅使用遮罩 Alpha，让固定半径的模糊副本从 0% 过渡到 100%。
            drawRect(brush = blurAlphaMask, blendMode = BlendMode.DstIn)
            drawRect(brush = overlay)
        }
    }
}

private fun Offset.toPixelOffset(width: Float, height: Float): Offset {
    return Offset(x * width, y * height)
}

/** 保存可供多个区域复用的静态背景绘制层。 */
@Stable
class ComposeStaticBackdropState internal constructor(
    internal val sourceLayer: GraphicsLayer,
)

/** 创建静态背景绘制层状态。 */
@Composable
fun rememberComposeStaticBackdropState(): ComposeStaticBackdropState {
    val sourceLayer = rememberGraphicsLayer()
    return remember(sourceLayer) {
        ComposeStaticBackdropState(sourceLayer)
    }
}

/** 记录已经完成模糊等处理、可供其他区域直接采样的静态内容。 */
fun Modifier.composeStaticBackdropSource(state: ComposeStaticBackdropState): Modifier {
    return drawWithContent {
        state.sourceLayer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(state.sourceLayer)
    }
}

/** 从静态背景层的指定对齐位置采样内容，不再施加额外模糊。 */
fun Modifier.composeStaticBackdropSample(
    state: ComposeStaticBackdropState,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp,
    overlayColor: Color = Color.Transparent,
): Modifier {
    return drawWithCache {
        val offsetXPx = offsetX.toPx()
        val offsetYPx = offsetY.toPx()
        onDrawBehind {
            val sourceSize = state.sourceLayer.size
            if (sourceSize.width > 0 && sourceSize.height > 0) {
                val relativeOffsetX = if (layoutDirection == LayoutDirection.Ltr) offsetXPx else -offsetXPx
                val sampleX = horizontalAlignment.align(
                    size.width.roundToInt(),
                    sourceSize.width,
                    layoutDirection,
                ) + relativeOffsetX
                val sampleY = verticalAlignment.align(
                    size.height.roundToInt(),
                    sourceSize.height,
                ) + offsetYPx
                withTransform({
                    translate(-sampleX, -sampleY)
                }) {
                    drawLayer(state.sourceLayer)
                }
            }
            drawRect(overlayColor)
        }
    }
}

/** 共享 Compose 背景采样层及其窗口坐标。 */
@Stable
class ComposeBackdropBlurState internal constructor(
    internal val sourceLayer: GraphicsLayer,
) {
    internal var sourcePositionInWindow by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberComposeBackdropBlurState(): ComposeBackdropBlurState {
    val sourceLayer = rememberGraphicsLayer()
    return remember(sourceLayer) {
        ComposeBackdropBlurState(sourceLayer)
    }
}

/** 记录供浮层采样的内容。可关闭 [drawSource]，单独显示清晰原图。 */
@JvmOverloads
fun Modifier.composeBackdropBlurSource(state: ComposeBackdropBlurState, drawSource: Boolean = true): Modifier {
    return onGloballyPositioned { coordinates ->
        state.sourcePositionInWindow = coordinates.positionInWindow()
    }.drawWithContent {
        state.sourceLayer.record {
            this@drawWithContent.drawContent()
        }
        if (drawSource) drawLayer(state.sourceLayer)
    }
}

/** 仅折射当前图片层，文字和图标由调用方绘制在上层。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun Modifier.composeLiquidGlass(cornerRadius: Dp): Modifier {
    return liquidGlassLayer(cornerRadius, backdrop = null)
}

/** 按浮层的实际位置取样背景，并仅对该区域应用玻璃折射。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun ComposeBackdropLiquidGlassLayer(
    state: ComposeBackdropBlurState,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
) {
    Box(modifier.liquidGlassLayer(cornerRadius, state))
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.liquidGlassLayer(cornerRadius: Dp, backdrop: ComposeBackdropBlurState?): Modifier {
    val layer = rememberGraphicsLayer()
    val glass = remember { LiquidGlassPhotoEffect() }
    var position by remember { mutableStateOf(Offset.Zero) }
    val positioned = if (backdrop == null) this else onGloballyPositioned { position = it.positionInWindow() }
    return positioned.clip(RoundedCornerShape(cornerRadius)).drawWithCache {
        // 反光可取到轮廓外约 0.12 倍短边；单张图片在自身边缘钳位。
        val padding = if (backdrop == null) 0 else ceil(size.minDimension * 0.125f).toInt() + 1
        val sampleSize = IntSize(size.width.roundToInt() + 2 * padding, size.height.roundToInt() + 2 * padding)
        val inset = padding.toFloat()
        layer.renderEffect = if (size.minDimension > 0f) {
            glass.create(size.width, size.height, cornerRadius.toPx(), padding).asComposeRenderEffect()
        } else null
        onDrawWithContent {
            layer.record(size = sampleSize) {
                if (backdrop == null) {
                    this@onDrawWithContent.drawContent()
                } else {
                    val offset = backdrop.sourcePositionInWindow - position
                    withTransform({ translate(offset.x + inset, offset.y + inset) }) {
                        drawLayer(backdrop.sourceLayer)
                    }
                }
            }
            withTransform({ translate(-inset, -inset) }) { drawLayer(layer) }
        }
    }
}

/** 带背景模糊、半透明白底、描边和阴影的 Compose 浮层。 */
@Composable
fun ComposeBackdropBlurWhiteBlock(
    state: ComposeBackdropBlurState,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    backgroundBlurRadius: Dp = 16.dp,
    strokeWidth: Dp = 1.dp,
    shadowColor: Color = Color(0x14000000),
    shadowBlurRadius: Dp = 32.dp,
    shadowSpread: Dp = 0.dp,
    backgroundColor: Color = ComposeColors.White80Percent,
    strokeColor: Color = Color.White,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurredLayer = rememberGraphicsLayer()
    val blurRadiusPx = with(LocalDensity.current) { backgroundBlurRadius.toPx() }
    val blurEffect = remember(blurRadiusPx) {
        BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
    }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    var targetPositionInWindow by remember { mutableStateOf(Offset.Zero) }

    SideEffect {
        blurredLayer.renderEffect = if (blurEffect.isSupported()) blurEffect else null
    }

    Box(
        modifier = modifier.composeWhiteBlockFrame(
            shape = shape,
            cornerRadius = cornerRadius,
            strokeWidth = strokeWidth,
            shadowColor = shadowColor,
            shadowBlurRadius = shadowBlurRadius,
            shadowSpread = shadowSpread,
            strokeColor = strokeColor,
            bodyModifier = Modifier
                .clip(shape)
                .onGloballyPositioned { coordinates ->
                    targetPositionInWindow = coordinates.positionInWindow()
                }
                .drawWithCache {
                    val sourceOffset = state.sourcePositionInWindow - targetPositionInWindow
                    val samplePadding = ceil(blurRadiusPx * 2f)
                    onDrawBehind {
                        // 仅模糊浮层附近的背景，保留卷积边缘，并按 source 边界维持 Clamp 行为。
                        val sampleLeft = max(0, floor(-sourceOffset.x - samplePadding).toInt())
                        val sampleTop = max(0, floor(-sourceOffset.y - samplePadding).toInt())
                        val sampleRight = min(
                            state.sourceLayer.size.width,
                            ceil(-sourceOffset.x + size.width + samplePadding).toInt(),
                        )
                        val sampleBottom = min(
                            state.sourceLayer.size.height,
                            ceil(-sourceOffset.y + size.height + samplePadding).toInt(),
                        )
                        if (sampleRight > sampleLeft && sampleBottom > sampleTop) {
                            blurredLayer.record(size = IntSize(sampleRight - sampleLeft, sampleBottom - sampleTop)) {
                                withTransform({ translate(-sampleLeft.toFloat(), -sampleTop.toFloat()) }) {
                                    drawLayer(state.sourceLayer)
                                }
                            }
                            withTransform({
                                translate(sourceOffset.x + sampleLeft, sourceOffset.y + sampleTop)
                            }) {
                                drawLayer(blurredLayer)
                            }
                        }
                        drawRect(backgroundColor)
                    }
                },
        ),
        content = content,
    )
}

private fun Modifier.composeWhiteBlockFrame(
    shape: RoundedCornerShape,
    cornerRadius: Dp,
    strokeWidth: Dp,
    shadowColor: Color,
    shadowBlurRadius: Dp,
    shadowSpread: Dp,
    strokeColor: Color,
    bodyModifier: Modifier,
): Modifier {
    return composeCenteredBlurShadow(
        cornerRadius = cornerRadius,
        shadowColor = shadowColor,
        blurRadius = shadowBlurRadius,
        shadowSpread = shadowSpread,
        shadowInset = strokeWidth / 2,
    )
        .then(bodyModifier)
        .border(strokeWidth, strokeColor, shape)
}

/**
 * 将调用方绘制的背景内容裁成圆形并模糊，再覆盖一层保持清晰边界的半透明颜色。
 */
@Composable
fun Modifier.composeBlurredCircleBackground(
    blurRadius: Dp = 4.dp,
    overlayColor: Color = ComposeColors.TextDesc.copy(alpha = 0.5f),
): Modifier {
    return clip(CircleShape)
        .drawWithContent {
            drawContent()
            drawRect(overlayColor)
        }
        .blur(blurRadius)
}
