package com.au.module_imagecompressed.compressor

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.DefaultMuxer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.au.module_android.Globals
import com.au.module_android.log.logdNoFile
import com.google.common.collect.ImmutableList
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val MAX_VIDEO_BITRATE = 12_000_000
private const val MAX_FRAME_RATE = 30
private const val MAX_VIDEO_LONG_SIDE = 3072
private const val MAX_VIDEO_SHORT_SIDE = 1728

/** 用视频轨的码率、帧率和尺寸判断是否需要重编码。 */
@OptIn(UnstableApi::class)
private data class SourceVideo(
    val mimeType: String,
    val audioMimeType: String?,
    val colorInfo: ColorInfo?,
    val candidateMimeTypes: List<String>,
    val bitrate: Int,
    val frameRate: Double,
    val width: Int,
    val height: Int,
)

private data class VideoEncoding(val mimeType: String, val encoder: MediaCodecInfo)

/**
 * 必须在协程中调用并挂起等待结果，禁止使用 runBlocking 阻塞主线程。
 *
 * 将本地 MP4 或 MOV 压缩为 MP4，优先保留视频编码，并保留主音轨、限制视频轨码率和帧率。
 * [limitResolutionTo3K] 开启时，按原宽高比将超出 3K 的画面缩小。
 * 调用方须先确认源容器。达标、无法解码或没有兼容的输出编码时返回 [source]。
 * 压缩产物由调用方在使用后删除。
 * 读取和编码错误向调用方传播。取消时停止重编码并清理未交付的文件。
 * 仅在需要转码时，于主线程启动转码前调用 [onCompressionStarting]。
 */
@OptIn(UnstableApi::class)
suspend fun compressVideo(
    source: Uri,
    limitResolutionTo3K: Boolean = false,
    onCompressionStarting: () -> Unit = {},
): Uri {
    val muxerFactory = DefaultMuxer.Factory()
    val video = withContext(Dispatchers.IO) { readSourceVideo(source, muxerFactory) } ?: return source
    val longSide = max(video.width, video.height)
    val shortSide = min(video.width, video.height)
    if (shortSide <= 0) throw IOException("Missing video dimensions")
    val targetShortSide = if (limitResolutionTo3K) {
        if (longSide > MAX_VIDEO_LONG_SIDE || shortSide > MAX_VIDEO_SHORT_SIDE) {
            val scaledShortSide = min(MAX_VIDEO_SHORT_SIDE, (shortSide.toLong() * MAX_VIDEO_LONG_SIDE / longSide).toInt())
            // 编码尺寸按偶数对齐，并向下取整到分辨率上限内。
            val evenShortSide = scaledShortSide / 2 * 2
            if (evenShortSide == 0) throw IOException("Cannot fit video dimensions within 3K")
            evenShortSide
        } else null
    } else null
    val reduceFrameRate = video.frameRate > MAX_FRAME_RATE
    if (targetShortSide == null && video.bitrate <= MAX_VIDEO_BITRATE && !reduceFrameRate) return source

    val presentation = targetShortSide?.let { Presentation.createForShortSide(it).copyWithUnsetSideRoundedTo(2) }
    val resized = presentation?.configure(video.width, video.height)
    // Media3 会交换竖屏帧的编码宽高，旋转信息由容器保留。
    val targetWidth = resized?.let { max(it.width, it.height) } ?: longSide
    val targetHeight = resized?.let { min(it.width, it.height) } ?: shortSide
    val targetBitrate = min(video.bitrate, MAX_VIDEO_BITRATE)
    val targetFrameRate = max(1, min(video.frameRate, MAX_FRAME_RATE.toDouble()).roundToInt())
    val encoding = withContext(Dispatchers.IO) {
        val muxableMimeTypes = muxerFactory.getSupportedSampleMimeTypes(C.TRACK_TYPE_VIDEO)
        video.candidateMimeTypes.firstNotNullOfOrNull { mimeType ->
            if (mimeType !in muxableMimeTypes) return@firstNotNullOfOrNull null
            val targetFormat = MediaFormat.createVideoFormat(mimeType, targetWidth, targetHeight).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFrameRate)
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            }
            val encoders = if (ColorInfo.isTransferHdr(video.colorInfo)) {
                EncoderUtil.getSupportedEncodersForHdrEditing(mimeType, video.colorInfo)
            } else {
                EncoderUtil.getSupportedEncoders(mimeType)
            }
            val supportedEncoders = encoders.filter {
                it.getCapabilitiesForType(mimeType).isFormatSupported(targetFormat)
            }
            val encoder = supportedEncoders.firstOrNull { EncoderUtil.isHardwareAccelerated(it, mimeType) }
                ?: supportedEncoders.firstOrNull()
            encoder?.let { VideoEncoding(mimeType, it) }
        }
    }
    if (encoding == null) {
        "".logdNoFile("ImageProcess") {
            "Video compression skipped: no compatible encoder for source codec=${video.mimeType}, " +
                "width=$targetWidth, height=$targetHeight, frameRate=$targetFrameRate, bitrate=$targetBitrate"
        }
        return source
    }
    "".logdNoFile("ImageProcess") {
        "Video compression target: sourceCodec=${video.mimeType}, targetCodec=${encoding.mimeType}, " +
            "encoder=${encoding.encoder.name}"
    }

    val app = Globals.app
    val output = CompressCacheConstManager.createCompressOutputFile("mp4")
    try {
        // Transformer 的启动、回调和取消使用同一个 Looper，实际编解码由 Media3 调度。
        withContext(Dispatchers.Main.immediate) {
            val settings = VideoEncoderSettings.Builder()
                .setBitrate(targetBitrate)
                .build()
            val encoder = DefaultEncoderFactory.Builder(app)
                .setRequestedVideoEncoderSettings(settings)
                .setVideoEncoderSelector { mimeType ->
                    if (mimeType == encoding.mimeType) ImmutableList.of(encoding.encoder) else ImmutableList.of()
                }
                .setEnableFormatFallback(false)
                .build()
            val transformer = Transformer.Builder(app)
                .setMuxerFactory(muxerFactory)
                .setEncoderFactory(encoder)
                .setVideoMimeType(encoding.mimeType)
                .apply { video.audioMimeType?.let { setAudioMimeType(it) } }
                .build()
            val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .apply {
                    if (reduceFrameRate) setFrameRate(MAX_FRAME_RATE)
                    if (presentation != null) setEffects(Effects(emptyList(), listOf(presentation)))
                }
                .build()
            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            continuation.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            continuation.resumeWithException(exportException)
                        }
                    })
                    onCompressionStarting()
                    transformer.start(item, output.absolutePath)
                }
            } catch (cancelled: CancellationException) {
                transformer.cancel()
                throw cancelled
            }
        }
        return output.toUri()
    } catch (error: Throwable) {
        output.delete()
        throw error
    }
}

// 轨道未声明码率或帧率时，只统计视频样本，避免把音频码率计入目标值。
@OptIn(UnstableApi::class)
private suspend fun readSourceVideo(source: Uri, muxerFactory: DefaultMuxer.Factory): SourceVideo? {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(Globals.app, source, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: throw IOException("Missing video track")
        val format = extractor.getTrackFormat(track)
        val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
        val audioMimeType = (0 until extractor.trackCount).firstNotNullOfOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.takeIf { it.startsWith("audio/") }
        }
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val hasSourceDecoder = codecs.findDecoderForFormat(format) != null
        val trackId = format.getInteger(MediaFormat.KEY_TRACK_ID, -1)
        // 系统为 Dolby Vision 的兼容基础层提供同一个 track ID。
        val compatibleHdrColor = if (mime == MimeTypes.VIDEO_DOLBY_VISION && trackId >= 0) {
            (0 until extractor.trackCount).firstNotNullOfOrNull { index ->
                val base = extractor.getTrackFormat(index)
                if (base.getString(MediaFormat.KEY_MIME) != MimeTypes.VIDEO_H265 ||
                    base.getInteger(MediaFormat.KEY_TRACK_ID, -1) != trackId
                ) return@firstNotNullOfOrNull null
                val colorInfo = MediaFormatUtil.getColorInfo(base)
                colorInfo?.takeIf {
                    ColorInfo.isTransferHdr(it) && codecs.findDecoderForFormat(base) != null
                }
            }
        } else null
        val colorInfo = compatibleHdrColor ?: MediaFormatUtil.getColorInfo(format)
        val unsupportedReason = when {
            audioMimeType != null && audioMimeType !in muxerFactory.getSupportedSampleMimeTypes(C.TRACK_TYPE_AUDIO) ->
                "audio codec cannot be muxed"
            !hasSourceDecoder && compatibleHdrColor == null ->
                "no compatible decoder for the source video"
            else -> null
        }
        if (unsupportedReason != null) {
            "".logdNoFile("ImageProcess") {
                "Video compression skipped: $unsupportedReason, videoMimeType=$mime, audioMimeType=$audioMimeType"
            }
            return null
        }
        val candidateMimeTypes = buildList {
            if (hasSourceDecoder) add(mime)
            if (mime == MimeTypes.VIDEO_DOLBY_VISION) {
                if (compatibleHdrColor != null) add(MimeTypes.VIDEO_H265)
            } else {
                if (!ColorInfo.isTransferHdr(colorInfo)) add(MimeTypes.VIDEO_H264)
                add(MimeTypes.VIDEO_H265)
            }
        }.distinct()
        var bitrate = format.getInteger(MediaFormat.KEY_BIT_RATE, 0)
        var fps = format.getNumber(MediaFormat.KEY_FRAME_RATE, 0).toDouble()
        if (bitrate <= 0 || !fps.isFinite() || fps <= 0) {
            val seconds = format.getLong(MediaFormat.KEY_DURATION, 0L) / 1_000_000.0
            if (seconds <= 0) throw IOException("Missing video duration")
            extractor.selectTrack(track)
            val context = currentCoroutineContext()
            var frames = 0L
            var bytes = 0L
            while (extractor.sampleSize >= 0) {
                context.ensureActive()
                bytes += extractor.sampleSize
                frames++
                if (!extractor.advance()) break
            }
            if (bitrate <= 0) bitrate = (bytes * 8.0 / seconds).toInt()
            if (!fps.isFinite() || fps <= 0) fps = frames / seconds
            if (bitrate <= 0 || fps <= 0) throw IOException("Empty video track")
        }
        return SourceVideo(
            mime, audioMimeType, colorInfo, candidateMimeTypes, bitrate, fps,
            width = format.getInteger(MediaFormat.KEY_WIDTH, 0),
            height = format.getInteger(MediaFormat.KEY_HEIGHT, 0),
        )
    } finally {
        extractor.release()
    }
}
