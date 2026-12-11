package com.allan.androidlearning.activities

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.database.Cursor
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.system.Os
import android.util.Xml
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.allan.androidlearning.R
import com.allan.androidlearning.databinding.FragmentMotionPhotoQueryBinding
import com.allan.classnameanno.EntryFrgName
import com.au.module_android.click.onClick
import com.au.module_androidui.ui.bindings.BindingFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val SAMPLE_LIMIT = 30
private const val SPECIAL_FORMAT = "_special_format"
private const val MOTION_PHOTO_FORMAT = 2
private const val CAMERA_NAMESPACE = "http://ns.google.com/photos/1.0/camera/"
private const val ITEM_NAMESPACE = "http://ns.google.com/photos/1.0/container/item/"

/** 对比相册索引和 URI 文件中的 Motion Photo 识别信息。 */
@EntryFrgName(customName = "Motion Photo 查询")
class MotionPhotoQueryFragment : BindingFragment<FragmentMotionPhotoQueryBinding>() {
    private val imagePermission = registerForActivityResult(RequestMultiplePermissions()) {
        if (view != null) runQuery()
    }

    override fun onBindingCreated(savedInstanceState: Bundle?) {
        binding.queryBtn.onClick {
            if (hasImageAccess()) {
                runQuery()
            } else {
                val permissions = when {
                    Build.VERSION.SDK_INT >= 34 -> arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                    )
                    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                imagePermission.launch(permissions)
            }
        }
    }

    private fun hasImageAccess(): Boolean {
        val context = requireContext()
        val readImages = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, readImages) == PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ) == PERMISSION_GRANTED)
    }

    private fun runQuery() {
        if (!hasImageAccess()) {
            binding.resultsTv.setText(R.string.motion_photo_query_no_permission)
            return
        }
        val resolver = requireContext().contentResolver
        binding.queryBtn.isEnabled = false
        binding.resultsTv.setText(R.string.motion_photo_query_running)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                binding.resultsTv.text = buildReport(resolver)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                binding.resultsTv.text = getString(R.string.motion_photo_query_failed, e.toString())
            } finally {
                if (view != null) binding.queryBtn.isEnabled = true
            }
        }
    }
}

private data class Sample(val id: Long, val name: String?, val mime: String?, val size: Long)

private suspend fun buildReport(resolver: ContentResolver): String = withContext(Dispatchers.IO) {
    val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    val args = Bundle().apply {
        putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(FileColumns.DATE_ADDED, FileColumns._ID))
        putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        putInt(ContentResolver.QUERY_ARG_LIMIT, SAMPLE_LIMIT)
    }
    val projection = arrayOf(FileColumns._ID, FileColumns.DISPLAY_NAME, FileColumns.MIME_TYPE, FileColumns.SIZE)
    val samples = checkNotNull(resolver.query(images, projection, args, null)) {
        "MediaStore.Images returned no cursor"
    }.use { cursor ->
        buildList {
            while (size < SAMPLE_LIMIT && cursor.moveToNext()) {
                add(Sample(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)))
            }
        }
    }
    val extension = if (Build.VERSION.SDK_INT >= 31) SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) else 0
    val header = "${Build.MANUFACTURER} ${Build.MODEL} · API ${Build.VERSION.SDK_INT} · S Extensions $extension"
    if (samples.isEmpty()) return@withContext "$header\n没有可读取的照片"

    val ids = samples.map { it.id.toString() }.toTypedArray()
    val byId = "${FileColumns._ID} IN (${ids.joinToString { "?" }})"
    val imageFormat = queryValues(resolver, images, SPECIAL_FORMAT, byId, ids) { it.getString(1) }
    val indexedXmp = queryValues(resolver, images, "xmp", byId, ids) { cursor ->
        if (cursor.isNull(1)) "NULL" else parseMotionXmp(cursor.getBlob(1))
    }
    val fileMatches = queryValues(
        resolver, files, SPECIAL_FORMAT, "$byId AND ${FileColumns.MEDIA_TYPE} = ? AND $SPECIAL_FORMAT = ?",
        ids + arrayOf(FileColumns.MEDIA_TYPE_IMAGE.toString(), MOTION_PHOTO_FORMAT.toString()),
    ) { it.getString(1) }

    buildString {
        appendLine(header)
        appendLine("最近 ${samples.size} 张可访问照片")
        appendLine("Images 投影 $SPECIAL_FORMAT · ${imageFormat.summary()}")
        appendLine("Images 投影 xmp · ${indexedXmp.summary()}")
        appendLine("Files 按图片类型及 $SPECIAL_FORMAT = $MOTION_PHOTO_FORMAT 筛选 · ${fileMatches.summary()}")
        for (sample in samples) {
            ensureActive()
            val uri = ContentUris.withAppendedId(images, sample.id)
            val originalXmp = inspect {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeBytes(ExifInterface.TAG_XMP)?.let(::parseMotionXmp) ?: "无 XMP"
                } ?: "无法打开"
            }
            val sef = inspect { inspectSamsungSef(resolver, uri) }
            appendLine()
            appendLine("${sample.name ?: "无文件名"}  [ID ${sample.id}]")
            appendLine("${sample.mime ?: "无 MIME"} · ${sample.size} B")
            appendLine("Images 格式 · ${imageFormat.getOrNull()?.let { it[sample.id] ?: "NULL" } ?: "查询失败"}")
            appendLine("Files 筛选 · ${fileMatches.getOrNull()?.let { if (sample.id in it) "命中" else "未命中" } ?: "查询失败"}")
            appendLine("索引 XMP · ${indexedXmp.getOrNull()?.let { it[sample.id] ?: "NULL" } ?: "查询失败"}")
            appendLine("原图 XMP · $originalXmp")
            appendLine("三星 SEF · $sef")
        }
    }
}

private fun queryValues(
    resolver: ContentResolver, uri: Uri, column: String, selection: String,
    selectionArgs: Array<String>, read: (Cursor) -> String?,
): Result<Map<Long, String?>> = runCatching {
    val cursor = checkNotNull(resolver.query(uri, arrayOf(FileColumns._ID, column), selection, selectionArgs, null))
    cursor.use {
        buildMap {
            while (it.moveToNext()) put(it.getLong(0), read(it))
        }
    }
}

private fun Result<Map<Long, String?>>.summary(): String =
    fold({ "返回 ${it.size} 行" }, { "${it.javaClass.simpleName} ${it.message.orEmpty()}" })

private fun inspect(read: () -> String): String =
    runCatching(read).getOrElse { "${it.javaClass.simpleName} ${it.message.orEmpty()}" }

private fun parseMotionXmp(bytes: ByteArray): String = inspect {
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setInput(bytes.inputStream(), null)
    }
    val fields = linkedSetOf<String>()
    fun isMotionField(namespace: String?, name: String): Boolean = when (namespace) {
        CAMERA_NAMESPACE -> name == "MotionPhoto" || name == "MicroVideo" || name == "MicroVideoOffset"
        ITEM_NAMESPACE -> name == "Semantic" || name == "Length"
        else -> false
    }
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType == XmlPullParser.START_TAG) {
            for (index in 0 until parser.attributeCount) {
                val name = parser.getAttributeName(index)
                if (isMotionField(parser.getAttributeNamespace(index), name)) {
                    fields.add("$name=${parser.getAttributeValue(index)}")
                }
            }
            val name = parser.name
            if (isMotionField(parser.namespace, name)) fields.add("$name=${parser.nextText()}")
        }
        parser.next()
    }
    fields.joinToString().ifEmpty { "有 XMP，未找到动态字段" }
}

private fun inspectSamsungSef(resolver: ContentResolver, uri: Uri): String {
    val asset = resolver.openAssetFileDescriptor(uri, "r") ?: return "无法打开"
    asset.use {
        val size = if (asset.declaredLength >= 0) asset.declaredLength else asset.parcelFileDescriptor.statSize - asset.startOffset
        if (size < 0) return "无法确定文件长度"
        if (size < 8) return "无 SEF"

        fun readAt(offset: Long, count: Int): ByteBuffer {
            require(offset >= 0 && offset <= size - count)
            val bytes = ByteArray(count)
            var read = 0
            while (read < count) {
                val length = Os.pread(asset.fileDescriptor, bytes, read, count - read, asset.startOffset + offset + read)
                check(length > 0)
                read += length
            }
            return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        }

        val footer = readAt(size - 8, 8)
        if (String(footer.array(), 4, 4, Charsets.US_ASCII) != "SEFT") return "无 SEF"
        val indexSize = footer.getInt(0).toLong()
        val indexOffset = size - 8 - indexSize
        if (indexSize < 12 || indexOffset <= 0) return "SEF 索引无效"
        val header = readAt(indexOffset, 12)
        if (String(header.array(), 0, 4, Charsets.US_ASCII) != "SEFH") return "SEF 索引无效"
        val count = header.getInt(8)
        if (count < 0 || count > (indexSize - 12) / 12) return "SEF 索引无效"

        // 读取三星 SEF 索引中的 MotionPhoto_Data 记录，避免扫描 JPEG 和视频数据。
        val recordName = "MotionPhoto_Data"
        val recordHeaderSize = 8 + recordName.length
        for (index in 0 until count) {
            val entry = readAt(indexOffset + 12 + index * 12L, 12)
            if (entry.getShort(2).toInt() != 0x0a30) continue
            val offset = indexOffset - entry.getInt(4)
            val length = entry.getInt(8)
            if (offset <= 0 || offset >= indexOffset || length <= recordHeaderSize || length > indexOffset - offset) continue
            val record = readAt(offset, recordHeaderSize)
            if (record.getInt(4) == recordName.length &&
                String(record.array(), 8, recordName.length, Charsets.US_ASCII) == recordName
            ) {
                return "$recordName · ${length - recordHeaderSize} B"
            }
        }
        return "有 SEF，未找到 MotionPhoto_Data"
    }
}
