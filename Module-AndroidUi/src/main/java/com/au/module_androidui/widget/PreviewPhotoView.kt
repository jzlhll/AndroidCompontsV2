package  com.au.module_androidui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import androidx.core.graphics.withSave
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.shape.ShapeAppearancePathProvider
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 支持预览图片缩放和平移的 ImageView。
 */
class PreviewPhotoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : ShapeableImageView(context, attrs, defStyleAttr) {

    // 图片基础适配矩阵。
    private val baseMatrix = Matrix()

    // 用户缩放和平移矩阵。
    private val suppMatrix = Matrix()

    // 最终应用到 ImageView 的矩阵。
    private val drawMatrix = Matrix()

    private val baseImageRect = RectF()

    // 临时计算图片显示区域。
    private val displayRect = RectF()

    // 当前矩阵数值缓存。
    private val matrixValues = FloatArray(9)

    private val imageShape = shapeAppearanceModel
    private val imageShapePath = Path()
    private val shapePathProvider = ShapeAppearancePathProvider.getInstance()
    private var initialHorizontalInset = 0
    private var initialBottomInset = 0
    private var preferredAspectRatio: Float? = null

    // 触摸系统判定滑动的阈值。
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // 双指缩放手势识别器。
    private val scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())

    // 回弹动画。
    private var snapBackAnimator: ValueAnimator? = null

    // 上一次触摸点横坐标。
    private var lastTouchX = 0f

    // 上一次触摸点纵坐标。
    private var lastTouchY = 0f

    // 按下时横坐标。
    private var downX = 0f

    // 按下时纵坐标。
    private var downY = 0f

    // 当前活跃手指 ID。
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    // 是否已经进入拖拽。
    private var isDragging = false

    // 是否锁定为 Matrix 绘制模式。
    private var matrixScaleTypeLocked = false

    init {
        // 圆角跟随矩阵变换后的图片边缘，视图本身只限定可绘制范围。
        shapeAppearanceModel = ShapeAppearanceModel.builder().build()
        super.setScaleType(ScaleType.MATRIX)
        matrixScaleTypeLocked = true
    }

    /** 设置图片初始适配区域的留白，放大和平移时使用整个控件的范围。 */
    fun setInitialInsets(horizontal: Int, bottom: Int) {
        initialHorizontalInset = horizontal
        initialBottomInset = bottom
        resetZoom()
    }

    /** 指定预览画面的宽高比，为空时使用 drawable 的比例。 */
    fun setDisplayAspectRatio(aspectRatio: Float?) {
        preferredAspectRatio = aspectRatio
        resetZoom()
    }

    /** 图片缩放或移动后同步叠加在同一区域的播放画面。 */
    var onDisplayBoundsChanged: ((Rect) -> Unit)? = null

    /** 返回当前预览画面区域，坐标相对于控件左上角。 */
    fun displayedImageBounds(): Rect? {
        if (preferredAspectRatio == null && imageShapePath.isEmpty) return null
        val bounds = getDisplayRect() ?: return null
        val result = Rect()
        bounds.round(result)
        return if (result.isEmpty) null else result
    }

    override fun setEnabled(enabled: Boolean) {
        if (!enabled) snapBackAnimator?.cancel()
        super.setEnabled(enabled)
    }

    /**
     * 重置缩放和平移状态。
     */
    fun resetZoom() {
        snapBackAnimator?.cancel()
        suppMatrix.reset()
        updateBaseMatrix()
        applyMatrix()
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        if (!matrixScaleTypeLocked) return
        if (preferredAspectRatio == null) {
            resetZoom()
        } else {
            // 视频首帧替换缩略图时保留用户的缩放和平移。
            updateBaseMatrix()
            applyMatrix()
        }
    }

    override fun setScaleType(scaleType: ScaleType?) {
        if (matrixScaleTypeLocked) {
            super.setScaleType(ScaleType.MATRIX)
            applyMatrix()
        } else {
            super.setScaleType(scaleType)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetZoom()
    }

    override fun onDraw(canvas: Canvas) {
        if (imageShapePath.isEmpty) return
        canvas.withSave {
            clipPath(imageShapePath)
            super.onDraw(this)
        }
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || drawable == null) {
            return super.onTouchEvent(event)
        }

        scaleGestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapBackAnimator?.cancel()
                activePointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                lastTouchX = event.x
                lastTouchY = event.y
                isDragging = false
                if (isZoomed()) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (scaleGestureDetector.isInProgress) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }

                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) return true

                val x = event.getX(pointerIndex)
                val y = event.getY(pointerIndex)
                val dx = x - lastTouchX
                val dy = y - lastTouchY

                if (!isDragging) {
                    isDragging = abs(x - downX) > touchSlop || abs(y - downY) > touchSlop
                }

                if (isDragging && isZoomed()) {
                    val shouldBlockPager = shouldBlockViewPager(dx, dy)
                    parent?.requestDisallowInterceptTouchEvent(shouldBlockPager)
                    if (shouldBlockPager) {
                        suppMatrix.postTranslate(dx, dy)
                        fixTranslation()
                        applyMatrix()
                    }
                }

                lastTouchX = x
                lastTouchY = y
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                handlePointerUp(event)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                animateSnapBack()
                return true
            }
        }

        return true
    }

    override fun onDetachedFromWindow() {
        snapBackAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    // 先确定画面区域，再等比填充实际封面，避免缩略图的比例改变视频区域。
    private fun updateBaseMatrix() {
        baseMatrix.reset()
        baseImageRect.setEmpty()
        val viewWidth = width - 2 * initialHorizontalInset
        val viewHeight = height - initialBottomInset
        if (viewWidth <= 0 || viewHeight <= 0) return

        val current = drawable
        val sourceWidth = current?.intrinsicWidth ?: 0
        val sourceHeight = current?.intrinsicHeight ?: 0
        val hasSourceSize = sourceWidth > 0 && sourceHeight > 0
        val aspectRatio = preferredAspectRatio ?: if (hasSourceSize) sourceWidth.toFloat() / sourceHeight else return
        val frameWidth = min(viewWidth.toFloat(), viewHeight * aspectRatio)
        val frameHeight = frameWidth / aspectRatio
        val left = (width - frameWidth) / 2f
        val top = (viewHeight - frameHeight) / 2f
        baseImageRect.set(left, top, left + frameWidth, top + frameHeight)
        if (!hasSourceSize) return

        val scale = max(frameWidth / sourceWidth, frameHeight / sourceHeight)
        baseMatrix.setScale(scale, scale)
        baseMatrix.postTranslate(
            baseImageRect.centerX() - sourceWidth * scale / 2f,
            baseImageRect.centerY() - sourceHeight * scale / 2f,
        )
    }

    // 应用基础矩阵与用户矩阵。
    private fun applyMatrix() {
        drawMatrix.set(baseMatrix)
        drawMatrix.postConcat(suppMatrix)
        imageMatrix = drawMatrix
        imageShapePath.rewind()
        getDisplayRect()?.let { shapePathProvider.calculatePath(imageShape, 1f, it, imageShapePath) }
        onDisplayBoundsChanged?.let { callback -> displayedImageBounds()?.let(callback) }
        invalidate()
    }

    // 修正位移，保证图片不会脱离预览区域。
    private fun fixTranslation() {
        val rect = getDisplayRect() ?: return
        val deltaX = translationToBounds(rect.left, rect.right, width.toFloat(), baseImageRect.centerX())
        val deltaY = translationToBounds(rect.top, rect.bottom, height.toFloat(), baseImageRect.centerY())

        if (deltaX != 0f || deltaY != 0f) {
            suppMatrix.postTranslate(deltaX, deltaY)
        }
    }

    // 未铺满该方向时保留初始中心，超出后允许拖到两端。
    private fun translationToBounds(start: Float, end: Float, viewport: Float, initialCenter: Float): Float {
        val size = end - start
        if (size > viewport) return min(max(0f, viewport - end), -start)
        val halfSize = size / 2f
        val center = min(max(initialCenter, halfSize), viewport - halfSize)
        return center - (start + halfSize)
    }

    // 松手后回弹到合法显示区域。
    private fun animateSnapBack() {
        val startValues = FloatArray(9)
        suppMatrix.getValues(startValues)
        val startTranslateX = startValues[Matrix.MTRANS_X]
        val startTranslateY = startValues[Matrix.MTRANS_Y]

        fixTranslation()
        val endValues = FloatArray(9)
        suppMatrix.getValues(endValues)
        val endTranslateX = endValues[Matrix.MTRANS_X]
        val endTranslateY = endValues[Matrix.MTRANS_Y]

        if (startTranslateX == endTranslateX && startTranslateY == endTranslateY) {
            applyMatrix()
            return
        }

        val startScaleX = startValues[Matrix.MSCALE_X]
        val startScaleY = startValues[Matrix.MSCALE_Y]
        suppMatrix.setValues(startValues)

        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = SNAP_BACK_DURATION
        animator.interpolator = DecelerateInterpolator()
        animator.addUpdateListener { animation ->
            val fraction = animation.animatedValue as Float
            matrixValues[Matrix.MSCALE_X] = startScaleX
            matrixValues[Matrix.MSCALE_Y] = startScaleY
            matrixValues[Matrix.MTRANS_X] = startTranslateX + (endTranslateX - startTranslateX) * fraction
            matrixValues[Matrix.MTRANS_Y] = startTranslateY + (endTranslateY - startTranslateY) * fraction
            matrixValues[Matrix.MSKEW_X] = 0f
            matrixValues[Matrix.MSKEW_Y] = 0f
            matrixValues[Matrix.MPERSP_0] = 0f
            matrixValues[Matrix.MPERSP_1] = 0f
            matrixValues[Matrix.MPERSP_2] = 1f
            suppMatrix.setValues(matrixValues)
            applyMatrix()
        }
        snapBackAnimator = animator
        animator.start()
    }

    // 根据当前拖动方向判断是否需要阻止 ViewPager 联动。
    private fun shouldBlockViewPager(dx: Float, dy: Float): Boolean {
        if (abs(dx) <= abs(dy)) return true
        val rect = getDisplayRect() ?: return false
        val threshold = rect.width() * HIDDEN_WIDTH_BLOCK_RATIO
        val remainHiddenWidth = if (dx > 0f) {
            max(-rect.left, 0f)
        } else {
            max(rect.right - width, 0f)
        }
        return remainHiddenWidth > threshold
    }

    // 处理多指切换时的活跃手指。
    private fun handlePointerUp(event: MotionEvent) {
        val upIndex = event.actionIndex
        val upId = event.getPointerId(upIndex)
        if (upId != activePointerId) return

        val newIndex = if (upIndex == 0) 1 else 0
        if (newIndex >= event.pointerCount) return

        activePointerId = event.getPointerId(newIndex)
        lastTouchX = event.getX(newIndex)
        lastTouchY = event.getY(newIndex)
    }

    // 当前是否处于放大状态。
    private fun isZoomed(): Boolean {
        return getSuppScale() > MIN_SUPP_SCALE + SCALE_EPSILON
    }

    // 获取用户缩放倍数。
    private fun getSuppScale(): Float {
        suppMatrix.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X]
    }

    // 获取当前图片显示区域。
    private fun getDisplayRect(): RectF? {
        if (baseImageRect.isEmpty) return null
        suppMatrix.mapRect(displayRect, baseImageRect)
        return displayRect
    }

    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (baseImageRect.isEmpty) return false
            val currentScale = getSuppScale()
            val maximumScale = max(MAX_SUPP_SCALE, max(width / baseImageRect.width(), height / baseImageRect.height()))
            val targetScale = min(max(currentScale * detector.scaleFactor, MIN_SUPP_SCALE), maximumScale)
            if (targetScale == MIN_SUPP_SCALE) {
                suppMatrix.reset()
            } else {
                val factor = targetScale / currentScale
                suppMatrix.postScale(factor, factor, detector.focusX, detector.focusY)
                fixTranslation()
            }
            applyMatrix()
            return true
        }
    }

    companion object {
        private const val MIN_SUPP_SCALE = 1f
        private const val MAX_SUPP_SCALE = 4f
        private const val SCALE_EPSILON = 0.01f
        private const val HIDDEN_WIDTH_BLOCK_RATIO = 0.1f
        private const val SNAP_BACK_DURATION = 180L
    }
}
