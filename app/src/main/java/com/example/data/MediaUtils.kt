package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class ProcessedMedia(
    val mediaType: String,
    val mediaData: String,
    val thumbnailData: String? = null,
    val durationMs: Long = 0L
)

object MediaUtils {
    private const val MAX_IMAGE_DIM = 720
    private const val MAX_IMAGE_DATA_CHARS = 260_000
    private const val MAX_VIDEO_DATA_CHARS = 380_000

    suspend fun processImageUri(context: Context, uri: Uri): ProcessedMedia? = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIM, MAX_IMAGE_DIM)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return@withContext null
            val scaled = scaleDownBitmap(decoded, MAX_IMAGE_DIM)
            val encoded = encodeBitmapToDataUri(scaled, MAX_IMAGE_DATA_CHARS)
            if (scaled != decoded) scaled.recycle()
            decoded.recycle()
            ProcessedMedia(mediaType = "IMAGE", mediaData = encoded)
        }.getOrNull()
    }

    suspend fun processVideoUri(context: Context, uri: Uri): ProcessedMedia? = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            var thumbData: String? = null
            var durationMs = 0L
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val scaled = scaleDownBitmap(frame, 640)
                    thumbData = encodeBitmapToDataUri(scaled, 180_000)
                    if (scaled != frame) scaled.recycle()
                    frame.recycle()
                }
            } finally {
                runCatching { retriever.release() }
            }

            // If video clip is small enough, encode as cloud-synced base64 data URI; otherwise keep thumbnail + playable URI
            val videoBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16384)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > 270_000) return@use null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }

            val mediaData = if (videoBytes != null) {
                val b64 = Base64.encodeToString(videoBytes, Base64.NO_WRAP)
                val dataUri = "data:video/mp4;base64,$b64"
                if (dataUri.length <= MAX_VIDEO_DATA_CHARS) dataUri else uri.toString()
            } else {
                uri.toString()
            }

            ProcessedMedia(
                mediaType = "VIDEO",
                mediaData = mediaData.take(MAX_VIDEO_DATA_CHARS),
                thumbnailData = thumbData,
                durationMs = durationMs
            )
        }.getOrNull()
    }

    fun decodeDataUriToBitmap(dataUri: String?): Bitmap? {
        if (dataUri.isNullOrBlank() || !dataUri.startsWith("data:image")) return null
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex == -1) return null
        return runCatching {
            val b64 = dataUri.substring(commaIndex + 1)
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    suspend fun resolvePlayableVideoUri(context: Context, mediaData: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            if (mediaData.startsWith("data:video")) {
                val comma = mediaData.indexOf(',')
                if (comma != -1) {
                    val bytes = Base64.decode(mediaData.substring(comma + 1), Base64.DEFAULT)
                    val tempFile = File(context.cacheDir, "kiki_video_${mediaData.hashCode()}.mp4")
                    if (!tempFile.exists()) {
                        FileOutputStream(tempFile).use { it.write(bytes) }
                    }
                    return@withContext Uri.fromFile(tempFile)
                }
            }
            Uri.parse(mediaData)
        }.getOrNull()
    }

    private fun encodeBitmapToDataUri(bitmap: Bitmap, maxChars: Int): String {
        var quality = 78
        while (quality >= 30) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            val uri = "data:image/jpeg;base64,$b64"
            if (uri.length <= maxChars || quality <= 34) {
                return uri.take(maxChars)
            }
            quality -= 12
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 30, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = width.toFloat() / height.toFloat()
        val (newW, newH) = if (ratio > 1f) {
            maxDim to (maxDim / ratio).toInt().coerceAtLeast(1)
        } else {
            (maxDim * ratio).toInt().coerceAtLeast(1) to maxDim
        }
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
