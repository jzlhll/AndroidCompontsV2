package com.au.module_android.utilsmedia

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.TextUtils
import androidx.annotation.Keep
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.au.module_android.Globals
import com.au.module_android.log.LogTag.TAG
import com.au.module_android.log.logd
import com.au.module_android.log.logdNoFile
import com.au.module_android.utilsfile.FileIOUtils
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext


/**
 * 为 MediaStore 图片 Uri 添加原图读取标记，避免读取时隐藏 GPS。
 * 无媒体位置权限或非 MediaStore 图片时返回原 Uri；权限由调用方申请。
 */
fun Uri.resolveUploadUri(): Uri {
    if (scheme != ContentResolver.SCHEME_CONTENT || authority != MediaStore.AUTHORITY) {
        return this
    }
    val segments = pathSegments
    if (segments.size < 4 || segments[1] != "images" || segments[2] != "media") {
        return this
    }
    if (ContextCompat.checkSelfPermission(
            Globals.app,
            Manifest.permission.ACCESS_MEDIA_LOCATION,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return this
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (MediaStore.getRequireOriginal(this)) this else MediaStore.setRequireOriginal(this)
    } else {
        MediaStore.setRequireOriginal(this)
    }
}

fun File.myParse() = UriParseHelper().parse(this)
fun Uri.myParse(context: Context = Globals.app) = UriParseHelper().parse(context.contentResolver, this)
fun Uri.myParse(cr: ContentResolver) = UriParseHelper().parse(cr, this)
suspend fun Uri.myParseSuspend(context: Context = Globals.app) = UriParseHelper().parseSuspend(context.contentResolver, this)
suspend fun Uri.myParseSuspend(cr: ContentResolver) = UriParseHelper().parseSuspend(cr, this)

/** 分享图片的准备结果，原始 URI 用于标识条目，预览和后续读取优先使用已复制的文件。 */
@Keep
data class PreparedSharedImage(
    val sourceUri: String,
    val mediaUri: String? = null,
    val sourceFilePath: String? = null,
) {
    val previewUri: Uri?
        get() = sourceFilePath?.let { File(it).toUri() } ?: mediaUri?.toUri()

    val isReady: Boolean
        get() = sourceFilePath != null || mediaUri != null
}

/**
 * 在临时分享授权有效时调用。相册条目可持续读取时复用其 Uri，其余图片按原始字节复制。
 * [directory] 由调用方管理，同一批次的每张图片使用不同的 [index]。
 * [hasImageLibraryAccess] 表示调用方已持有完整或有限的图片库权限。
 * 不支持的 Uri 或非图片返回 null，文件准备失败和协程取消向调用方传播。
 */
suspend fun Uri.prepareSharedImage(
    directory: File,
    index: Int,
    hasImageLibraryAccess: Boolean,
): PreparedSharedImage? = withContext(Dispatchers.IO) {
    val uri = this@prepareSharedImage
    currentCoroutineContext().ensureActive()
    if (!isContentScheme(uri) && !isFileScheme(uri)) {
        return@withContext null
    }
    val parsed = uri.myParse()
    if (!parsed.isUriImage()) {
        "".logdNoFile { "skip non-image shared URI: provider=${uri.authority}, mimeType=${parsed.mimeType}" }
        return@withContext null
    }
    val sourceUri = uri.toString()
    if (hasImageLibraryAccess) {
        resolveSharedMediaUri(uri)?.let {
            return@withContext PreparedSharedImage(sourceUri, mediaUri = it.toString())
        }
    }
    val fileName = parsed.name.substringAfterLast('/').substringAfterLast('\\')
    val extension = parsed.extension
    require(extension.isNotEmpty() && extension.all { it.isLetterOrDigit() }) {
        "Shared image extension is unavailable"
    }
    check(directory.mkdirs() || directory.isDirectory) { "Cannot create shared image cache" }
    val name = fileName.substringBeforeLast('.', fileName).ifBlank { "shared_photo" }
    val output = File(directory, "${index}_$name.$extension")
    val temporary = File(directory, "${output.name}.part")
    try {
        // 完整复制源文件字节，不解码、重编码或重写 EXIF、XMP 等元数据。
        val bytes = Globals.app.contentResolver.openInputStream(uri)?.use { input ->
            temporary.outputStream().use { target -> input.copyTo(target) }
        } ?: throw IOException("Shared image stream is unavailable")
        currentCoroutineContext().ensureActive()
        check(bytes > 0 && temporary.renameTo(output)) { "Cannot publish shared image cache" }
        val mediaUri = if (hasImageLibraryAccess && isContentScheme(uri)) {
            val mediaPrefix = "${ContentResolver.SCHEME_CONTENT}://${MediaStore.AUTHORITY}/"
            val embeddedUri = uri.pathSegments.singleOrNull { it.startsWith(mediaPrefix) }?.toUri()
            embeddedUri?.let { resolveSharedMediaUri(it, sharedFile = output) }
        } else {
            null
        }
        "".logd {
            "shared image cached: provider=${uri.authority}, sizeBytes=$bytes, file=${output.name}, " +
                "matchedMediaStore=${mediaUri != null}"
        }
        PreparedSharedImage(sourceUri = sourceUri, mediaUri = mediaUri?.toString(), sourceFilePath = output.absolutePath)
    } finally {
        temporary.delete()
    }
}

private suspend fun resolveSharedMediaUri(uri: Uri, sharedFile: File? = null): Uri? {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
    val app = Globals.app
    val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val resolver = app.contentResolver
    return try {
        val mediaUri = when (uri.authority) {
            MediaStore.AUTHORITY -> uri
            "com.android.externalstorage.documents", "com.android.providers.media.documents" -> {
                if (!DocumentsContract.isDocumentUri(app, uri)) return null
                MediaStore.getMediaUri(app, uri) ?: return null
            }
            else -> return null
        }
        val parts = mediaUri.pathSegments
        val isImageUri = parts.size == 4 && parts[1] == "images" && parts[2] == "media"
        val isFileUri = parts.size == 3 && parts[1] == "file"
        if (!isImageUri && !isFileUri) return null
        val id = parts.last().toLongOrNull() ?: return null
        val volume = parts.first()
        val selection = if (volume == MediaStore.VOLUME_EXTERNAL) {
            "${MediaStore.MediaColumns._ID} = ?"
        } else {
            "${MediaStore.MediaColumns._ID} = ? AND ${MediaStore.MediaColumns.VOLUME_NAME} = ?"
        }
        val args = if (volume == MediaStore.VOLUME_EXTERNAL) arrayOf(id.toString()) else arrayOf(id.toString(), volume)
        // 查询相册集合，确认即使单个分享 Uri 的临时授权结束，应用仍可读取该条目。
        val visible = resolver.query(images, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)
            ?.use { it.moveToFirst() } == true
        if (!visible) return null
        val canonical = ContentUris.withAppendedId(images, id)
        val readableUri = canonical.resolveUploadUri()
        if (sharedFile == null) {
            resolver.openFileDescriptor(readableUri, "r")?.use { canonical }
        } else {
            // 内嵌 URI 只提供候选条目，分享内容可能是编辑版本。
            resolver.openInputStream(readableUri)?.use { input ->
                canonical.takeIf { sharedFile.hasSameContent(input) }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "".logdNoFile { "Shared image MediaStore lookup unavailable: ${e.javaClass.simpleName}" }
        null
    }
}

private suspend fun File.hasSameContent(mediaInput: InputStream): Boolean {
    val context = currentCoroutineContext()
    val sharedBytes = ByteArray(DEFAULT_BUFFER_SIZE)
    val mediaBytes = ByteArray(DEFAULT_BUFFER_SIZE)
    val media = DataInputStream(mediaInput)
    return inputStream().use { shared ->
        var count = shared.read(sharedBytes)
        while (count != -1) {
            context.ensureActive()
            try {
                media.readFully(mediaBytes, 0, count)
            } catch (_: EOFException) {
                return@use false
            }
            for (index in 0 until count) {
                if (sharedBytes[index] != mediaBytes[index]) return@use false
            }
            count = shared.read(sharedBytes)
        }
        media.read() == -1
    }
}

fun isUrlHasImage(url: String): Boolean {
    val lowUrl = url.lowercase()
    return (lowUrl.endsWith(".jpg")
            || lowUrl.endsWith(".jpeg")
            || lowUrl.endsWith(".png")
            || lowUrl.endsWith(".heic"))
}

fun isHasHttp(path: String): Boolean {
    if (TextUtils.isEmpty(path)) {
        return false
    }
    return path.startsWith("http") || path.startsWith("https")
}

fun isFileScheme(uri: Uri) = uri.scheme == ContentResolver.SCHEME_FILE

fun isContentScheme(uri: Uri) = uri.scheme == ContentResolver.SCHEME_CONTENT

/**
 * 基本上都已经拷贝过的图才能如此操作。
 */
fun isPicCanCompress(path:String) = isUrlHasImage(path) && !isHasHttp(path)

/**
 * 获取Uri的文件大小
 */
fun Uri.length(cr: ContentResolver, schemeForce:String? = null) : Long {
    var resultLength = -1L
    when (schemeForce ?: scheme) {
        ContentResolver.SCHEME_FILE -> {
            // Try to get content length from content scheme uri or file scheme uri
            var fileDescriptor: ParcelFileDescriptor? = null
            try {
                fileDescriptor = cr.openFileDescriptor(this, "r")
                    ?: throw Exception("Content provider recently crashed")
                resultLength = fileDescriptor.statSize
            } catch (e: Exception) {
                logdNoFile("UrlUtil") { e.message ?: e.javaClass.simpleName }
                resultLength = -1L
            } finally {
                fileDescriptor?.close()
            }
        }

        ContentResolver.SCHEME_CONTENT -> {
            // Try to get content length from the content provider column OpenableColumns.SIZE
            // which is recommended to implement by all the content providers
            var cursor: Cursor? = null
            try {
                cursor = cr.query(
                    this,
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null
                ) ?: throw Exception("Content provider returned null or crashed")
                val sizeColumnIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeColumnIndex != -1 && cursor.count > 0) {
                    cursor.moveToFirst()
                    resultLength = cursor.getLong(sizeColumnIndex)
                } else {
                    resultLength = -1L
                }
            } catch (e: Exception) {
                logdNoFile("UrlUtil") { e.message ?: e.javaClass.simpleName }
                resultLength = -1L
            } finally {
                cursor?.close()
            }

            if (resultLength == -1L) {
                resultLength = this.length(cr, ContentResolver.SCHEME_FILE)
            }

            if (resultLength == -1L) {
                cr.openInputStream(this)?.use {
                    resultLength = it.available().toLong()
                }
            }
        }
        ContentResolver.SCHEME_ANDROID_RESOURCE -> {
            // Try to get content length from content scheme uri, file scheme uri or android resource scheme uri
            var assetFileDescriptor: AssetFileDescriptor? = null
            try {
                assetFileDescriptor = cr.openAssetFileDescriptor(this, "r")
                    ?: throw Exception("Content provider recently crashed")
                resultLength = assetFileDescriptor.length
            } catch (e: Exception) {
                logdNoFile("UrlUtil") { e.message ?: e.javaClass.simpleName }
                resultLength = -1L
            } finally {
                assetFileDescriptor?.close()
            }
        }
    }

    return resultLength
}

/**
 * 判断 Uri 是否来源于当前应用
 * - 对 `content://` 类型的 Uri，验证其 ContentProvider 的包名
 * - 对 `file://` 类型的 Uri，验证文件路径是否位于应用私有目录
 */
fun Uri.isFromMyApp(context: Context): Boolean {
    val packageName = context.packageName
    return when (scheme) {
        ContentResolver.SCHEME_CONTENT -> {
            // 检查 ContentProvider 的包名
            val auth = authority ?: return false
            try {
                val providerInfo = context.packageManager.resolveContentProvider(auth, 0)
                providerInfo?.packageName == packageName
            } catch (_: Exception) {
                false
            }
        }
        ContentResolver.SCHEME_FILE -> {
            // 检查文件路径是否在应用私有目录中
            val path = path ?: return false
            val appDirs = listOfNotNull(
                context.filesDir?.absolutePath,
                context.cacheDir?.absolutePath,
                context.externalCacheDir?.absolutePath
            )
            appDirs.any { path.startsWith(it) }
        }
        else -> false
    }
}

fun Uri.copyToCache(name:String? = null) : File? {
    return try {
        Globals.app.contentResolver.openInputStream(this)?.use { inputStream ->
            val file = File(Globals.app.cacheDir, name ?: System.currentTimeMillis().toString())
            FileIOUtils.writeFileFromInputStream(file, inputStream, false)
            file
        }
    } catch (e: FileNotFoundException) {
        e.printStackTrace()
        null
    }
}


/**
 * 判断URI对应的资源是否存在
 * @param context 上下文（建议使用Application Context，避免内存泄漏）
 * @return 1 存在
 *         0 不存在
 *         -1 权限不足
 *         -2 其他错误
 */
fun Uri.isUriExists(context: Context = Globals.app): Int {
    var inputStream: InputStream? = null
    try {
        // 核心逻辑：尝试打开URI对应的输入流
        inputStream = context.contentResolver.openInputStream(this)
        // 输入流不为空则说明资源存在
        return if (inputStream != null) 1 else 0
    } catch (_: FileNotFoundException) {
        // 明确的“资源不存在”异常
        return 0
    } catch (e: SecurityException) {
        // 权限不足，无法访问该URI
        logdNoFile(TAG) { "访问URI权限不足: $this, $e" }
        return -1
    } catch (e: java.lang.Exception) {
        // 其他异常（如URI格式错误、资源被占用等）
        logdNoFile(TAG) { "检查URI失败: $this, $e" }
        return -2
    } finally {
        // 关闭输入流，避免资源泄漏
        if (inputStream != null) {
            try {
                inputStream.close()
            } catch (e: IOException) {
                logdNoFile(TAG) { "关闭输入流失败: $e" }
            }
        }
    }
}
