package com.au.module_androidui.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.AttributeSet
import android.util.SizeF
import android.view.View
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt

data class GlassElement(
    val position: PointF,
    val size: SizeF,
    val scale: Float,
    val cornerRadius: Float,
    val elevation: Float,
    val centerDistortion: Float,
    val tint: Color,
    val darkness: Float,
    val warpEdges: Float,
    val blur: Float
)

/** 使用 AGSL 绘制玻璃区域，可直接取样同一窗口中的位图 ImageView。 */
class LiquidGlassView : View {
    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) : super(context, attrs, defStyleAttr)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var backdrop: BitmapBackdrop? = null
    private val impl: ILiquidGlass

    init {
        impl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidTLiquidGlass()
        } else {
            LowerLiquidGlass()
        }
    }

    private abstract class ILiquidGlass {
        abstract fun onElementsChanged()
        abstract fun applyRenderEffectTo(target: View)
        abstract fun onDraw(canvas: Canvas)
        abstract fun getActiveTarget(): View?
    }

    private inner class LowerLiquidGlass : ILiquidGlass() {
        private val nightColor = "#80333333".toColorInt()
        private val dayColor = "#80ffffff".toColorInt()

        init {
            val isNight = isNightMode()
            val color = if (isNight) nightColor else dayColor
            paint.color = color
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
        }

        private fun isNightMode(): Boolean {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return mode == Configuration.UI_MODE_NIGHT_YES
        }

        override fun onElementsChanged() {
            invalidate()
        }

        override fun applyRenderEffectTo(target: View) {
            // 低版本不支持 RenderEffect，忽略
        }

        override fun onDraw(canvas: Canvas) {
            val cornerRadius = elements.getOrNull(0)?.cornerRadius ?: 0f
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), cornerRadius, cornerRadius, paint)
        }

        override fun getActiveTarget(): View? = null
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private inner class AndroidTLiquidGlass : ILiquidGlass() {
        private val shader = LiquidGlassShader()
        private var renderEffectTarget: View? = null

        private val defaultShader: Shader by lazy {
            val bitmap = createBitmap(1, 1)
            bitmap.eraseColor(Color.TRANSPARENT)
            BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }

        override fun onElementsChanged() {
            shader.update(elements)
            renderEffectTarget?.let { target ->
                target.setRenderEffect(shader.renderEffect())
            } ?: invalidate()
        }

        override fun applyRenderEffectTo(target: View) {
            renderEffectTarget = target
            shader.update(elements)
            target.setRenderEffect(shader.renderEffect())
        }

        override fun onDraw(canvas: Canvas) {
            // 设置内容 Shader（仅在手动 onDraw 时需要，RenderEffect 会自动处理）
            val image = backdrop
            if (image == null) shader.update(elements)
            val currentContentShader = image?.shaderFor(this@LiquidGlassView) ?: contentShader ?: defaultShader
            shader.runtimeShader.setInputShader("contents", currentContentShader)

            paint.shader = shader.runtimeShader
            if (image == null) {
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            } else {
                canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), image.cornerRadius, image.cornerRadius, paint)
            }
        }

        override fun getActiveTarget(): View? = renderEffectTarget
    }

    var elements: List<GlassElement> = emptyList()
        set(value) {
            field = value
            impl.onElementsChanged()
        }

    // 默认背景内容 Shader（透明）
    var contentShader: Shader? = null
        set(value) {
            field = value
            invalidate()
        }

    /** 按 [source] 的裁切矩阵取样。[sampledBitmap] 可传同一照片的预模糊副本，圆角单位为像素。 */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    @JvmOverloads
    fun setBackdropImage(source: ImageView, cornerRadius: Float, sampledBitmap: Bitmap? = null) {
        val drawable = requireNotNull(source.drawable as? BitmapDrawable) { "Expected a bitmap drawable" }
        backdrop = BitmapBackdrop(source, drawable, sampledBitmap ?: drawable.bitmap, cornerRadius)
        if (width > 0 && height > 0) {
            elements = listOf(photoLens(width.toFloat(), height.toFloat(), cornerRadius))
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && w > 0 && h > 0) {
            backdrop?.let { elements = listOf(photoLens(w.toFloat(), h.toFloat(), it.cornerRadius)) }
        }
    }

    /**
     * 将此液体玻璃效果应用于目标 View，使用 RenderEffect (API 33+)。
     * 这比 onDraw 更高效，并且会自动处理内容。
     */
    fun applyRenderEffectTo(target: View) {
        impl.applyRenderEffectTo(target)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        impl.onDraw(canvas)
    }

    /**
     * 创建一个填满 View 的圆角矩形（自动计算最大圆角，呈胶囊形或圆形）。
     */
    fun setupFullCapsule() {
        val target = impl.getActiveTarget() ?: this
        target.post {
            if (target.width > 0 && target.height > 0) {
                val radius = minOf(target.width, target.height) / 2f
                setupFullRoundedRect(radius)
            }
        }
    }

    /**
     * 创建一个填满 View 的圆角矩形，指定圆角半径。
     */
    fun setupFullRoundedRect(cornerRadius: Float) {
        val target = impl.getActiveTarget() ?: this
        target.post {
            if (target.width > 0 && target.height > 0) {
                elements = listOf(photoLens(target.width.toFloat(), target.height.toFloat(), cornerRadius))
            }
        }
    }
}

/** 将源位图的像素经 ImageView 的裁切矩阵映射到玻璃控件的本地坐标。 */
private class BitmapBackdrop(
    private val source: ImageView,
    private val drawable: BitmapDrawable,
    private val sampledBitmap: Bitmap,
    val cornerRadius: Float,
) {
    private val shader = BitmapShader(sampledBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val matrix = Matrix()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun shaderFor(target: View): BitmapShader {
        matrix.reset()
        source.transformMatrixToGlobal(matrix)
        target.transformMatrixToLocal(matrix)
        matrix.preTranslate((source.paddingLeft - source.scrollX).toFloat(), (source.paddingTop - source.scrollY).toFloat())
        matrix.preConcat(source.imageMatrix)
        val bounds = drawable.bounds
        matrix.preTranslate(bounds.left.toFloat(), bounds.top.toFloat())
        matrix.preScale(
            bounds.width().toFloat() / sampledBitmap.width,
            bounds.height().toFloat() / sampledBitmap.height,
        )
        shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        shader.setLocalMatrix(matrix)
        return shader
    }
}

/** 按像素尺寸生成覆盖单个圆角区域的液态玻璃效果，供 View 和 Compose 的图片层共用。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createLiquidGlassEffect(width: Float, height: Float, cornerRadius: Float): RenderEffect {
    return LiquidGlassPhotoEffect().create(width, height, cornerRadius)
}

/** 每个绘制层复用一个实例，尺寸变化时只更新镜片参数和 RenderEffect。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiquidGlassPhotoEffect {
    private val shader = LiquidGlassShader()

    /** 尺寸与圆角均为像素，输入图层四周各预留 [samplePadding] 像素的真实背景。 */
    fun create(width: Float, height: Float, cornerRadius: Float, samplePadding: Int = 0): RenderEffect {
        val inset = samplePadding.toFloat()
        shader.update(listOf(photoLens(width, height, cornerRadius, inset)))
        shader.runtimeShader.setFloatUniform("resolution", width + 2f * inset, height + 2f * inset)
        return shader.renderEffect()
    }
}

private fun photoLens(width: Float, height: Float, cornerRadius: Float, inset: Float = 0f): GlassElement {
    return GlassElement(
        position = PointF(inset, inset),
        size = SizeF(width, height),
        scale = 0f,
        cornerRadius = minOf(cornerRadius, width / 2f, height / 2f),
        elevation = 0f,
        centerDistortion = 0f,
        tint = Color.valueOf(1f, 1f, 1f, 0.025f),
        darkness = 0.56f,
        warpEdges = 0.76f,
        blur = 0f,
    )
}

/** 将玻璃区域参数写入已有的多区域 AGSL 着色器。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidGlassShader {
    val runtimeShader = RuntimeShader(AndroidTLiquidGlassUtil2().liquidGlassView2).apply {
        setFloatUniform("resolution", 0f, 0f)
    }
    private val maxElements = 10
    private val positions = FloatArray(maxElements * 2)
    private val sizes = FloatArray(maxElements * 2)
    private val scales = FloatArray(maxElements)
    private val radii = FloatArray(maxElements)
    private val elevations = FloatArray(maxElements)
    private val centerDistortions = FloatArray(maxElements)
    private val tints = FloatArray(maxElements * 4)
    private val darkness = FloatArray(maxElements)
    private val warpEdges = FloatArray(maxElements)
    private val blurs = FloatArray(maxElements)

    fun renderEffect(): RenderEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "contents")

    fun update(elements: List<GlassElement>) {
        val elementsCount = minOf(elements.size, maxElements)
        runtimeShader.setIntUniform("elementsCount", elementsCount)

        for (i in 0 until elementsCount) {
            val element = elements[i]
            positions[i * 2] = element.position.x
            positions[i * 2 + 1] = element.position.y
            sizes[i * 2] = element.size.width
            sizes[i * 2 + 1] = element.size.height
            scales[i] = element.scale
            radii[i] = element.cornerRadius
            elevations[i] = element.elevation
            centerDistortions[i] = element.centerDistortion

            tints[i * 4] = element.tint.red()
            tints[i * 4 + 1] = element.tint.green()
            tints[i * 4 + 2] = element.tint.blue()
            tints[i * 4 + 3] = element.tint.alpha()

            darkness[i] = element.darkness
            warpEdges[i] = element.warpEdges
            blurs[i] = element.blur
        }

        runtimeShader.setFloatUniform("glassPositions", positions)
        runtimeShader.setFloatUniform("glassSizes", sizes)
        runtimeShader.setFloatUniform("glassScales", scales)
        runtimeShader.setFloatUniform("cornerRadii", radii)
        runtimeShader.setFloatUniform("elevations", elevations)
        runtimeShader.setFloatUniform("centerDistortions", centerDistortions)
        runtimeShader.setFloatUniform("glassTints", tints)
        runtimeShader.setFloatUniform("glassDarkness", darkness)
        runtimeShader.setFloatUniform("glassWarpEdges", warpEdges)
        runtimeShader.setFloatUniform("glassBlurs", blurs)
    }
}
