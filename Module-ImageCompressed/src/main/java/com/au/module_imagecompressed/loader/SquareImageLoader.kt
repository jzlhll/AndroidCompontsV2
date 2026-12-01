package com.au.module_imagecompressed.loader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 独立的图片加载工具类，专注于使用 ImageDecoder 实现加载并裁剪为正方形 Bitmap。
 *
 * 不依赖项目其他组件，自包含逻辑。
 * 注意：ImageDecoder 仅在 Android P (API 28) 及以上版本可用。
 */
object SquareImageLoader {

    /** 缩放后的图片及其原图短边，供下游评分使用。 */
    data class LoadedImage(val bitmap: Bitmap, val originalShortEdge: Int)

    /** 从显示方向的原图中心取正方形，缩放至 [targetSide]，跳过短边小于 [ignoreSide] 的图片。 */
    fun load(context: Context, uri: Uri, targetSide: Int, ignoreSide: Int? = null): LoadedImage? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            var originalShortEdge = 0
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val side = min(width, height)
                originalShortEdge = side
                require(ignoreSide == null || side >= ignoreSide)

                val scaledWidth = (width.toDouble() * targetSide / side).roundToInt()
                val scaledHeight = (height.toDouble() * targetSide / side).roundToInt()
                decoder.setTargetSize(scaledWidth, scaledHeight)

                // 在缩放后的坐标中居中裁方，两侧裁掉的宽度或高度最多相差一像素。
                val left = (scaledWidth - targetSide) / 2
                val top = (scaledHeight - targetSide) / 2
                decoder.crop = Rect(left, top, left + targetSide, top + targetSide)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
            }

            LoadedImage(bitmap, originalShortEdge)
        } catch (_: Exception) {
            null
        }
    }
}
