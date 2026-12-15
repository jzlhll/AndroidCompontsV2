package com.au.module_imagecompressed.compressor

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.exifinterface.media.ExifInterface
import com.au.module_android.utilsmedia.MagicMimeDetector
import java.io.File
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.w3c.dom.Element

/** 在 IO 线程生成独立的 Motion Photo 副本。失败时抛出异常，调用方负责清理输出文件。 */
suspend fun writeMotionPhoto(jpeg: File, video: File, output: File) {
    require(MagicMimeDetector.detectImageMimeType(jpeg) == "image/jpeg")
    val mime = requireNotNull(MagicMimeDetector.detectVideoMimeType(video))
    require(mime == "video/mp4" || mime == "video/quicktime")
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(video.absolutePath)
        val tracks = (0 until extractor.trackCount).map {
            requireNotNull(extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME))
        }
        val primary = tracks.indexOfFirst { it.startsWith("video/") }
        require(primary >= 0 && tracks[primary] in setOf("video/avc", "video/hevc", "video/av01"))
        val audio = tracks.filter { it.startsWith("audio/") }
        require(audio.isEmpty() || audio == listOf("audio/mp4a-latm"))
        extractor.selectTrack(primary)
        require(extractor.sampleTime >= 0)
    } finally {
        extractor.release()
    }
    currentCoroutineContext().ensureActive()
    val length = video.length()
    jpeg.copyTo(output, overwrite = true)
    val exif = ExifInterface(output)
    val metadata = motionPhotoXmp(exif.getAttributeBytes(ExifInterface.TAG_XMP), mime, length)
    // APP1 的 16 位长度包含长度字段和 XMP 标识。
    require(metadata.length + 31 <= 65535)
    exif.setAttribute(ExifInterface.TAG_XMP, metadata)
    exif.saveAttributes()
    require(ExifInterface(output).hasMotionPhotoMetadata())
    output.appendMotionVideo(video, length)
}

private suspend fun File.appendMotionVideo(video: File, length: Long) {
    java.io.FileOutputStream(this, true).use { out ->
        video.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                written += count
            }
            require(written == length)
        }
    }
}

// 保留原有拍摄信息，只替换动态照片字段和容器目录。
private fun motionPhotoXmp(existing: ByteArray?, mime: String, length: Long): String {
    val camera = "http://ns.google.com/photos/1.0/camera/"
    val container = "http://ns.google.com/photos/1.0/container/"
    val rdf = "http://www.w3.org/1999/02/22-rdf-syntax-ns#"
    val xml = """
        <x:xmpmeta xmlns:x="adobe:ns:meta/">
          <rdf:RDF xmlns:rdf="$rdf">
            <rdf:Description rdf:about="" xmlns:Camera="$camera" xmlns:Container="$container"
                xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                Camera:MotionPhoto="1" Camera:MotionPhotoVersion="1" Camera:MotionPhotoPresentationTimestampUs="-1">
              <Container:Directory><rdf:Seq>
                <rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="Primary" Item:Mime="image/jpeg"/></rdf:li>
                <rdf:li rdf:parseType="Resource"><Container:Item Item:Semantic="MotionPhoto" Item:Mime="$mime" Item:Length="$length"/></rdf:li>
              </rdf:Seq></Container:Directory>
            </rdf:Description>
          </rdf:RDF>
        </x:xmpmeta>
    """.trimIndent()
    if (existing == null) return xml
    val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
    parser.setEntityResolver { _, _ -> throw IllegalArgumentException("External XMP entity") }
    val document = parser.parse(existing.inputStream())
    val descriptions = document.getElementsByTagNameNS(rdf, "Description")
    for (index in 0 until descriptions.length) {
        val node = descriptions.item(index) as Element
        for (name in listOf("MotionPhoto", "MotionPhotoVersion", "MotionPhotoPresentationTimestampUs",
            "MicroVideo", "MicroVideoVersion", "MicroVideoOffset", "MicroVideoPresentationTimestampUs")) {
            node.removeAttributeNS(camera, name)
            val fields = node.getElementsByTagNameNS(camera, name)
            for (n in fields.length - 1 downTo 0) fields.item(n).let { it.parentNode.removeChild(it) }
        }
        // Media3 逐个检查 Description，任一缺少标记都会提前返回。
        node.setAttributeNS(camera, "Camera:MotionPhoto", "1")
        node.setAttributeNS(camera, "Camera:MotionPhotoVersion", "1")
        node.setAttributeNS(camera, "Camera:MotionPhotoPresentationTimestampUs", "-1")
    }
    val directories = document.getElementsByTagNameNS(container, "Directory")
    for (index in directories.length - 1 downTo 0) directories.item(index).let { it.parentNode.removeChild(it) }
    val properties = parser.parse(xml.byteInputStream()).getElementsByTagNameNS(rdf, "Description").item(0)
    document.getElementsByTagNameNS(rdf, "RDF").item(0).appendChild(document.importNode(properties, true))
    val output = StringWriter()
    TransformerFactory.newInstance().newTransformer().apply {
        setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
        setOutputProperty(OutputKeys.ENCODING, "US-ASCII")
        transform(DOMSource(document), StreamResult(output))
    }
    return output.toString()
}
