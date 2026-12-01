package com.allan.frameplayer

import android.content.ContentResolver
import android.net.Uri
import android.os.storage.StorageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.au.module_android.Globals
import com.au.module_android.log.logEx
import com.au.module_android.simpleflow.createStatusStateFlow
import com.au.module_android.simpleflow.setError
import com.au.module_android.simpleflow.setLoading
import com.au.module_android.simpleflow.setSuccess
import com.au.module_android.simpleflow.setUninitialized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream

/** 选择器直接播放授权 URI，外部来源全部复制成功后再交给播放器。 */
class VideoSourceViewModel : ViewModel() {
    private val _videoFlow = createStatusStateFlow<List<Uri>>()
    val videoFlow = _videoFlow.asStateFlow()
    private var importJob: Job? = null

    fun openPickedVideo(uri: Uri) {
        importJob?.cancel()
        _videoFlow.setSuccess(listOf(uri))
    }

    fun close() {
        importJob?.cancel()
        _videoFlow.setUninitialized()
    }

    fun importVideos(sources: Collection<Uri>) {
        importJob?.cancel()
        _videoFlow.setLoading()
        importJob = viewModelScope.launch {
            try {
                val videos = withContext(Dispatchers.IO) { copyVideos(sources) }
                _videoFlow.setSuccess(videos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                logEx(throwable = e) { "Video import failed" }
                _videoFlow.setError(e)
            }
        }
    }

    private suspend fun copyVideos(sources: Collection<Uri>): List<Uri> {
        require(sources.isNotEmpty())
        val directory = (Globals.app as FramePlayerApp).importDirectory
        if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create video cache")
        val files = mutableListOf<File>()
        val buffer = ByteArray(64 * 1024)
        try {
            for (uri in sources) {
                currentCoroutineContext().ensureActive()
                openSource(uri).use { input ->
                    val target = File.createTempFile("video-", ".media", directory)
                    files.add(target)
                    target.outputStream().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                    if (target.length() == 0L) throw IOException("Empty video stream")
                }
            }
            currentCoroutineContext().ensureActive()
            return files.map(Uri::fromFile)
        } catch (e: Exception) {
            files.forEach { it.delete() }
            throw e
        }
    }

    private fun openSource(uri: Uri): InputStream {
        val app = Globals.app
        return when (uri.scheme) {
            ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_ANDROID_RESOURCE -> {
                require(uri.authority?.substringAfterLast('@') != app.packageName + ".fileprovider")
                app.contentResolver.openInputStream(uri) ?: throw IOException("Video provider unavailable")
            }
            ContentResolver.SCHEME_FILE, null -> {
                val path = File(requireNotNull(uri.path))
                require(path.isAbsolute)
                val file = path.canonicalFile
                // 旧式文件分享只接收共享存储中的普通文件。
                val storage = requireNotNull(app.getSystemService(StorageManager::class.java))
                require(storage.getStorageVolume(file) != null && file.isFile)
                require(!file.path.contains("/Android/data/", ignoreCase = true) &&
                    !file.path.contains("/Android/obb/", ignoreCase = true))
                file.inputStream()
            }
            else -> throw IOException("Unsupported video source")
        }
    }
}
