package com.au.module_android.utilsmedia

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.WorkerThread
import androidx.core.net.toUri
import com.au.module_android.Globals
import com.au.module_android.log.logdNoFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream

/**
 * 为需要在临时授权结束后继续读取文件的应用导入分享内容。
 * 在 IO 线程上为每批分享创建一个实例，复用该批次已有的读取授权。
 */
class SharedFileImporter @WorkerThread constructor(private val directory: File) {
    private val resolver = Globals.app.contentResolver
    private val hasAllFilesAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
    private val persistedReadUris = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()

    /** [copiedFile] 是此次导入创建的副本，由调用方在移除记录或回滚时删除。 */
    data class ImportedFile(val uri: Uri, val size: Long, val copiedFile: File? = null)

    /** 在临时读授权有效时传入分享的 content URI。无法长期读取时将分享内容复制到目标目录。 */
    @WorkerThread
    suspend fun importFile(uri: Uri): ImportedFile {
        val context = currentCoroutineContext()
        context.ensureActive()
        require(isContentScheme(uri)) { "Expected a shared content URI" }
        val directUri = when {
            uri in persistedReadUris -> uri
            hasAllFilesAccess -> uri.resolveSharedMediaUri()
            else -> null
        }
        if (directUri != null) {
            // 从可读取的描述符获取导入大小，长度未知时复制并统计实际字节数。
            val size = try {
                resolver.openAssetFileDescriptor(directUri, "r")?.use { it.length }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uri.logdNoFile { "Read shared file length failed: ${e.javaClass.simpleName}" }
                null
            }
            if (size != null && size >= 0) {
                return ImportedFile(directUri, size)
            }
        }
        check(directory.mkdirs() || directory.isDirectory) { "Cannot create import directory" }
        val target = File.createTempFile("import-", ".bin", directory)
        try {
            resolver.openInputStream(uri).use { input ->
                checkNotNull(input) { "Cannot open shared file" }
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        context.ensureActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        output.write(buffer, 0, count)
                    }
                }
            }
            val size = target.length()
            val mediaUri = if (hasAllFilesAccess) uri.resolveSharedMediaUri(target) else null
            context.ensureActive()
            if (mediaUri != null && target.delete()) return ImportedFile(mediaUri, size)
            return ImportedFile(Uri.fromFile(target), size, target)
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
    }
}

private suspend fun Uri.resolveSharedMediaUri(sharedFile: File? = null): Uri? {
    val app = Globals.app
    val resolver = app.contentResolver
    return try {
        val mediaUri = if (sharedFile != null) {
            val prefix = "${ContentResolver.SCHEME_CONTENT}://${MediaStore.AUTHORITY}/"
            pathSegments.singleOrNull { it.startsWith(prefix) }?.toUri() ?: return null
        } else {
            // 带参数的 URI 可能指定了不同的读取方式，保留分享方给出的内容。
            if (encodedQuery != null || encodedFragment != null) return null
            when (authority) {
                MediaStore.AUTHORITY -> this
                "com.android.externalstorage.documents", "com.android.providers.media.documents" -> {
                    if (!DocumentsContract.isDocumentUri(app, this)) return null
                    MediaStore.getMediaUri(app, this) ?: return null
                }
                else -> return null
            }
        }
        val parts = mediaUri.pathSegments
        // 只复用公共卷中的文件条目。系统选择器、缩略图等 URI 继续使用分享副本。
        val volume = parts.firstOrNull() ?: return null
        if (volume != MediaStore.VOLUME_EXTERNAL && volume !in MediaStore.getExternalVolumeNames(app)) return null
        val collection: (String) -> Uri = when {
            parts.size == 3 && parts[1] == "file" -> MediaStore.Files::getContentUri
            parts.size == 3 && parts[1] == "downloads" -> MediaStore.Downloads::getContentUri
            parts.size != 4 || parts[2] != "media" -> return null
            parts[1] == "images" -> MediaStore.Images.Media::getContentUri
            parts[1] == "video" -> MediaStore.Video.Media::getContentUri
            parts[1] == "audio" -> MediaStore.Audio.Media::getContentUri
            else -> return null
        }
        val id = parts.last().toLongOrNull() ?: return null
        // 从集合查询并保留实际存储卷，避免跨卷同 ID 匹配到其他文件。
        val actualVolume = resolver.query(collection(volume), arrayOf(MediaStore.MediaColumns.VOLUME_NAME),
            "${MediaStore.MediaColumns._ID} = ?", arrayOf(id.toString()), null)?.use {
            if (it.count == 1 && it.moveToFirst()) it.getString(0) else null
        } ?: return null
        val canonical = ContentUris.withAppendedId(collection(actualVolume), id)
        if (sharedFile == null) {
            canonical
        } else {
            resolver.openInputStream(canonical)?.use { input ->
                canonical.takeIf { sharedFile.hasSameContent(input) }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logdNoFile { "Shared file MediaStore lookup unavailable: ${e.javaClass.simpleName}" }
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
