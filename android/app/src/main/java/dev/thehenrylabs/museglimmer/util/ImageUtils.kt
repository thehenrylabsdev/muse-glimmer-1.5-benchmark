package dev.thehenrylabs.museglimmer.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import dev.thehenrylabs.museglimmer.data.AttachedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    private const val MAX_EDGE_PX = 1024
    private const val JPEG_QUALITY = 85

    suspend fun encodeUriToBase64Image(context: Context, uri: Uri): AttachedImage? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

                var sampleSize = 1
                while (max(boundsOpts.outWidth / sampleSize, boundsOpts.outHeight / sampleSize) > MAX_EDGE_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext null

                val longest = max(decoded.width, decoded.height)
                val scaled = if (longest > MAX_EDGE_PX) {
                    val ratio = MAX_EDGE_PX.toFloat() / longest.toFloat()
                    val targetW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                    val targetH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                val output = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                val bytes = output.toByteArray()
                val width = scaled.width
                val height = scaled.height
                scaled.recycle()

                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val fileName = resolveFileName(context, uri) ?: "image.jpg"

                AttachedImage(
                    dataUrl = "data:image/jpeg;base64,$base64",
                    fileName = fileName,
                    sizeKb = (bytes.size / 1024).coerceAtLeast(1),
                    width = width,
                    height = height,
                )
            } catch (_: Exception) {
                null
            }
        }

    fun decodeDataUrlBitmap(dataUrl: String): Bitmap? {
        return try {
            val comma = dataUrl.indexOf(',')
            val b64 = if (comma >= 0) dataUrl.substring(comma + 1) else dataUrl
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
