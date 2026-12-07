package com.allan.androidlearning.androidui.shadow

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import com.au.module_android.utils.withIOThread
import com.au.module_androiduiex.styles.createRegularGlassBackdrop
import com.au.module_imagecompressed.loader.SYS_MIN_SIZE
import com.au.module_imagecompressed.loader.loadThumbnailUriOrFile

/** 两种测试页使用相同的缩略图和 Regular 玻璃采样图。 */
class AuDebugShadowPhoto(val image: Bitmap, val regularBackdrop: Bitmap?)

suspend fun loadAuDebugShadowPhoto(context: Context, uri: Uri): AuDebugShadowPhoto? = withIOThread {
    val image = loadThumbnailUriOrFile(context, uri, SYS_MIN_SIZE) ?: return@withIOThread null
    val backdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        createRegularGlassBackdrop(context, image)
    } else null
    AuDebugShadowPhoto(image, backdrop)
}
