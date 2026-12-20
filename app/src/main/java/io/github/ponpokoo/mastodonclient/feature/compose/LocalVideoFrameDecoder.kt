package io.github.ponpokoo.mastodonclient.feature.compose

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.Scale
import coil3.size.pxOrElse
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.ensureActive

internal fun ImageRequest.Builder.localVideoFrame(): ImageRequest.Builder =
    decoderFactory(LocalVideoFrameDecoder.Factory)
        .memoryCacheKeyExtra("local-video-frame", "v1")

internal data class VideoThumbnailSize(val width: Int, val height: Int, val sampled: Boolean)

internal fun computeVideoThumbnailSize(
    srcWidth: Int,
    srcHeight: Int,
    dstWidth: Int?,
    dstHeight: Int?,
    fill: Boolean,
): VideoThumbnailSize? {
    if (srcWidth <= 0 || srcHeight <= 0) return null
    val scale = when {
        dstWidth != null && dstHeight != null -> {
            val scaleX = dstWidth.toDouble() / srcWidth
            val scaleY = dstHeight.toDouble() / srcHeight
            if (fill) maxOf(scaleX, scaleY) else minOf(scaleX, scaleY)
        }
        dstWidth != null -> dstWidth.toDouble() / srcWidth
        dstHeight != null -> dstHeight.toDouble() / srcHeight
        else -> 1.0
    }.coerceAtMost(1.0)
    val width = (srcWidth * scale).roundToInt().coerceAtLeast(1)
    val height = (srcHeight * scale).roundToInt().coerceAtLeast(1)
    return VideoThumbnailSize(width = width, height = height, sampled = width < srcWidth || height < srcHeight)
}

internal class LocalVideoFrameDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {
    override suspend fun decode(): DecodeResult {
        coroutineContext.ensureActive()
        val file = source.file().toFile()
        val retriever = MediaMetadataRetriever()
        val frame: Bitmap?
        val isSampled: Boolean
        try {
            retriever.setDataSource(file.path)
            coroutineContext.ensureActive()
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val rotated = rotation == 90 || rotation == 270
            val srcWidth = if (rotated) rawHeight else rawWidth
            val srcHeight = if (rotated) rawWidth else rawHeight
            val dstWidth = options.size.width.pxOrElse { -1 }.takeIf { it > 0 }
            val dstHeight = options.size.height.pxOrElse { -1 }.takeIf { it > 0 }
            val target = computeVideoThumbnailSize(
                srcWidth = srcWidth,
                srcHeight = srcHeight,
                dstWidth = dstWidth,
                dstHeight = dstHeight,
                fill = options.scale == Scale.FILL,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && target != null) {
                val scaled = retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    target.width,
                    target.height,
                )
                if (scaled != null) {
                    frame = scaled
                    isSampled = target.sampled
                } else {
                    frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(-1L)
                    isSampled = false
                }
            } else {
                val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(-1L)
                if (raw != null && target != null && target.sampled) {
                    val scaled = Bitmap.createScaledBitmap(raw, target.width, target.height, true)
                    if (scaled !== raw) raw.recycle()
                    frame = scaled
                    isSampled = true
                } else {
                    frame = raw
                    isSampled = false
                }
            }
        } catch (error: RuntimeException) {
            throw IOException("Unable to decode video frame", error)
        } finally {
            runCatching { retriever.release() }
        }
        coroutineContext.ensureActive()
        val bitmap = frame ?: throw IOException("Unable to decode video frame")
        return DecodeResult(image = bitmap.asImage(), isSampled = isSampled)
    }

    internal object Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder =
            LocalVideoFrameDecoder(result.source, options)
    }
}
