package com.isabgroup.pimsg.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_VIDEO_MS = 120_000L
private const val MAX_UPLOAD_BYTES = 50L * 1024 * 1024
private const val COMPRESS_ABOVE_BYTES = 45L * 1024 * 1024

/** Devolve um ficheiro novo (cortado aos 2 minutos e/ou comprimido) ou null se o original serve. */
@OptIn(UnstableApi::class)
suspend fun prepareVideo(context: Context, uri: Uri): File? {
    var durationMs = 0L
    var width = 0
    var height = 0
    withContext(Dispatchers.IO) {
        val meta = MediaMetadataRetriever()
        try {
            meta.setDataSource(context, uri)
            fun number(key: Int) = meta.extractMetadata(key)?.toLongOrNull() ?: 0L
            durationMs = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val w = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
            val h = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
            val turned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180L != 0L
            width = if (turned) h else w
            height = if (turned) w else h
        } finally {
            meta.release()
        }
    }
    val size = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L
    }
    if (durationMs <= MAX_VIDEO_MS && size <= MAX_UPLOAD_BYTES) return null

    // Tamanho estimado depois do corte.
    val estimated = if (durationMs > MAX_VIDEO_MS) size * MAX_VIDEO_MS / durationMs else size
    val compress = size < 0 || estimated > COMPRESS_ABOVE_BYTES
    val output = File(context.cacheDir, "video_${java.util.UUID.randomUUID()}.mp4")

    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { continuation ->
            val item = MediaItem.Builder().setUri(uri)
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(MAX_VIDEO_MS).build())
                .build()
            val edited = EditedMediaItem.Builder(item)
            val builder = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        continuation.resume(Unit)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        output.delete()
                        continuation.resumeWithException(ApiException(400, "Não foi possível preparar o vídeo."))
                    }
                })
            if (compress) {
                if (minOf(width, height) > 720) {
                    val targetHeight = if (height > width) 1280 else 720
                    edited.setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(targetHeight))))
                }
                builder.setVideoMimeType(MimeTypes.VIDEO_H264)
                builder.setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(2_500_000).build())
                        .build()
                )
            }
            val transformer = builder.build()
            continuation.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post { transformer.cancel(); output.delete() }
            }
            transformer.start(edited.build(), output.absolutePath)
        }
    }
    return output
}
