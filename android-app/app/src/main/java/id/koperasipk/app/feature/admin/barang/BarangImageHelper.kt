package id.koperasipk.app.feature.admin.barang

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Helper utilities for capturing, compressing, caching, and decoding product photos.
 */
object BarangImageHelper {

    private const val MAX_CACHE_ENTRIES = 80

    private val bitmapCache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
                return size > MAX_CACHE_ENTRIES
            }
        }
    )

    private fun cacheKeyFor(raw: String): String = "${raw.length}:${raw.hashCode()}"

    fun createCameraOutputUri(context: Context): Uri {
        val dir = File(context.cacheDir, "barang_images").apply { mkdirs() }
        val file = File(dir, "barang_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun encodeUriToDataUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 512,
        jpegQuality: Int = 78,
    ): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotationDegrees = readExifRotation(context, uri)
            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true).also {
                    if (it !== rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            val currentMax = max(oriented.width, oriented.height)
            val scaled = if (currentMax > maxDimension) {
                val ratio = maxDimension.toFloat() / currentMax.toFloat()
                val targetW = (oriented.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (oriented.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            scaled.recycle()
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } catch (_: Exception) {
            null
        }
    }

    fun decodeDataUriToImageBitmap(gambar: String?): ImageBitmap? {
        val raw = gambar?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val key = cacheKeyFor(raw)
        bitmapCache.get(key)?.let { return it }
        return try {
            val b64Payload = if (raw.startsWith("data:", ignoreCase = true)) {
                raw.substringAfter("base64,", missingDelimiterValue = "")
            } else {
                raw
            }
            if (b64Payload.isBlank()) return null
            val bytes = Base64.decode(b64Payload, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { decoded ->
                bitmapCache.put(key, decoded)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Composable
    fun rememberBarangImageBitmap(gambar: String?): ImageBitmap? {
        val raw = remember(gambar) { gambar?.trim().orEmpty() }
        val key = remember(raw) { if (raw.isEmpty()) "" else cacheKeyFor(raw) }
        var bitmap by remember(key) {
            mutableStateOf(if (key.isEmpty()) null else bitmapCache.get(key))
        }
        LaunchedEffect(key) {
            if (key.isNotEmpty() && bitmap == null) {
                bitmap = withContext(Dispatchers.Default) {
                    decodeDataUriToImageBitmap(raw)
                }
            }
        }
        return bitmap
    }

    private fun readExifRotation(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }
}
