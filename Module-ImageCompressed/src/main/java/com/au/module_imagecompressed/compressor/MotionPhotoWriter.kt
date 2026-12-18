package com.au.module_imagecompressed.compressor

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.au.module_android.Globals
import com.au.module_android.utilsmedia.MagicMimeDetector
import java.io.File
import java.io.IOException
import java.io.StringWriter
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * 在 IO 线程生成独立的 Motion Photo 副本，将不兼容的音轨转为 AAC，移除副本中的 Apple 厂商标记。
 * 失败时抛出异常，调用方负责清理输出文件。
 */
suspend fun writeMotionPhoto(jpeg: File, video: File, output: File) {
    require(MagicMimeDetector.detectImageMimeType(jpeg) == "image/jpeg")
    val mime = requireNotNull(MagicMimeDetector.detectVideoMimeType(video))
    require(mime == "video/mp4" || mime == "video/quicktime")
    val extractor = MediaExtractor()
    val needsAudioConversion = try {
        extractor.setDataSource(video.absolutePath)
        val tracks = (0 until extractor.trackCount).map {
            requireNotNull(extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME))
        }
        val primary = tracks.indexOfFirst { it.startsWith("video/") }
        require(primary >= 0 && tracks[primary] in setOf("video/avc", "video/hevc", "video/av01"))
        extractor.selectTrack(primary)
        require(extractor.sampleTime >= 0)
        val audio = tracks.filter { it.startsWith("audio/") }
        audio.isNotEmpty() && audio.singleOrNull() != MimeTypes.AUDIO_AAC
    } finally {
        extractor.release()
    }
    currentCoroutineContext().ensureActive()
    if (!needsAudioConversion) {
        composeMotionPhoto(jpeg, video, mime, output)
        return
    }

    // iPhone 实况照片的 MOV 可能携带 PCM 音轨，转换时保留主视频，避免整张照片降级为静态图。
    val converted = CompressCacheConstManager.createCompressOutputFile("mp4")
    try {
        exportMotionVideoWithAac(video, converted)
        composeMotionPhoto(jpeg, converted, "video/mp4", output)
    } finally {
        converted.delete()
    }
}

@OptIn(UnstableApi::class)
private suspend fun exportMotionVideoWithAac(source: File, target: File) = withContext(Dispatchers.Main.immediate) {
    val transformer = Transformer.Builder(Globals.app)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .build()
    // 在 Transformer 所属的 Looper 上等待完成或停止导出，再由调用方清理临时文件。
    val result = try {
        suspendCancellableCoroutine<ExportResult> { continuation ->
            transformer.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    continuation.resume(exportResult)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    continuation.resumeWithException(exportException)
                }
            })
            transformer.start(MediaItem.fromUri(source.toUri()), target.absolutePath)
        }
    } catch (cancelled: CancellationException) {
        transformer.cancel()
        throw cancelled
    }
    if (result.videoFrameCount <= 0 || result.audioMimeType != MimeTypes.AUDIO_AAC) {
        throw IOException("Invalid motion video export: frames=${result.videoFrameCount}, audio=${result.audioMimeType}")
    }
}

private suspend fun composeMotionPhoto(jpeg: File, video: File, mime: String, output: File) {
    val length = video.length()
    jpeg.copyTo(output, overwrite = true)
    val exif = ExifInterface(output)
    // 三星相册对 Apple 来源的 JPEG 只检查增益图，会跳过 Motion Photo 识别。
    if (exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().equals("Apple", ignoreCase = true)) {
        exif.setAttribute(ExifInterface.TAG_MAKE, null)
    }
    val metadata = motionPhotoXmp(exif.getAttributeBytes(ExifInterface.TAG_XMP), mime, length)
    // APP1 的 16 位长度包含长度字段和 XMP 标识。
    require(metadata.length + 31 <= 65535)
    exif.setAttribute(ExifInterface.TAG_XMP, metadata)
    exif.saveAttributes()
    val videoOffset = output.length()
    output.appendMotionVideo(video)
    if (output.length() - videoOffset != length) throw IOException("Motion video length changed while copying")
    val savedXmp = ExifInterface(output).getAttributeBytes(ExifInterface.TAG_XMP)
    if (!savedXmp.contentEquals(metadata.toByteArray())) throw IOException("Motion photo XMP changed while saving")
}

private suspend fun File.appendMotionVideo(video: File) {
    java.io.FileOutputStream(this, true).use { out ->
        video.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
            }
        }
    }
}

private const val CAMERA = "http://ns.google.com/photos/1.0/camera/"
private const val CONTAINER = "http://ns.google.com/photos/1.0/container/"
private const val ITEM = "http://ns.google.com/photos/1.0/container/item/"
private const val RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#"

// 只合并主图的顶层描述，避免把嵌套结构中的属性提升为主图属性。
private fun motionPhotoXmp(existing: ByteArray?, mime: String, length: Long): String {
    val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
    parser.setEntityResolver { _, _ -> throw IllegalArgumentException("External XMP entity") }
    val source = existing?.let { parser.parse(it.inputStream()) }

    // ExifInterface 会保留主图后的增益图，重建目录时按原图记录的长度将它放在视频之前。
    val gainMapEntry = source?.getElementsByTagNameNS(CONTAINER, "Item")?.let { items ->
        (0 until items.length).firstNotNullOfOrNull { index ->
            val item = items.item(index) as Element
            if (item.getAttributeNS(ITEM, "Semantic") != "GainMap") return@firstNotNullOfOrNull null
            val size = item.getAttributeNS(ITEM, "Length").toLong()
            require(size > 0)
            """<rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="GainMap" Item:Mime="image/jpeg" Item:Length="$size"/></rdf:li>"""
        }
    }.orEmpty()
    val xml = """
        <x:xmpmeta xmlns:x="adobe:ns:meta/">
          <rdf:RDF xmlns:rdf="$RDF">
            <rdf:Description rdf:about="" xmlns:GCamera="$CAMERA" xmlns:Container="$CONTAINER"
                xmlns:Item="$ITEM" GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1">
              <Container:Directory><rdf:Seq>
                <rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="Primary" Item:Mime="image/jpeg"/></rdf:li>
                $gainMapEntry
                <rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="MotionPhoto" Item:Mime="$mime" Item:Length="$length"/></rdf:li>
              </rdf:Seq></Container:Directory>
            </rdf:Description>
          </rdf:RDF>
        </x:xmpmeta>
    """.trimIndent()
    if (source == null) return xml
    val document = parser.parse(xml.byteInputStream())
    val target = document.getElementsByTagNameNS(RDF, "Description").item(0) as Element
    val rdf = requireNotNull(source.getElementsByTagNameNS(RDF, "RDF").item(0))
    for (index in 0 until rdf.childNodes.length) {
        val description = rdf.childNodes.item(index) as? Element ?: continue
        if (description.namespaceURI != RDF || description.localName != "Description") continue
        for (i in 0 until description.attributes.length) {
            target.copyPhotoProperty(description.attributes.item(i))
        }
        for (i in 0 until description.childNodes.length) {
            val child = description.childNodes.item(i)
            if (child is Element) target.copyPhotoProperty(child)
        }
    }

    val output = StringWriter()
    TransformerFactory.newInstance().newTransformer().apply {
        setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
        setOutputProperty(OutputKeys.ENCODING, "US-ASCII")
        transform(DOMSource(document), StreamResult(output))
    }
    return output.toString()
}

private fun Element.copyPhotoProperty(property: Node) {
    val name = property.localName
    when (property.namespaceURI) {
        RDF -> return
        XMLConstants.XMLNS_ATTRIBUTE_NS_URI -> if (property.nodeValue in setOf(CAMERA, CONTAINER, ITEM, RDF)) return
        CAMERA -> when (name) {
            "MotionPhoto", "MotionPhotoVersion",
            "MicroVideo", "MicroVideoVersion", "MicroVideoOffset", "MicroVideoPresentationTimestampUs" -> return
            "MotionPhotoPresentationTimestampUs" -> {
                val time = property.textContent.trim().toLongOrNull() ?: return
                if (time < 0) return
                setAttributeNS(CAMERA, "GCamera:MotionPhotoPresentationTimestampUs", time.toString())
                return
            }
        }
        CONTAINER -> if (name == "Directory") return
    }
    if (property is Element) {
        appendChild(ownerDocument.importNode(property, true))
    } else {
        setAttributeNS(property.namespaceURI, property.nodeName, property.nodeValue)
    }
}
