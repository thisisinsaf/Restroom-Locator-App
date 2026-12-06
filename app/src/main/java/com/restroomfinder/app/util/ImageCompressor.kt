package com.restroomfinder.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Validates and compresses images picked from gallery or captured via camera before uploading.
 */
object ImageCompressor {

    private const val MAX_AVATAR_DIMENSION_PX = 512
    private const val JPEG_QUALITY = 82

    data class CompressedImage(
        val bytes: ByteArray,
        val mimeType: String
    )

    sealed interface CompressionResult {
        data class Success(val image: CompressedImage) : CompressionResult
        data class Invalid(val error: ImageUploadValidator.ImageValidationError) : CompressionResult
        data object DecodeFailed : CompressionResult
    }

    suspend fun compressAvatarFromUri(
        context: Context,
        uri: Uri
    ): CompressionResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)
        val rawBytes = runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext CompressionResult.DecodeFailed

        val validationError = ImageUploadValidator.validateAvatar(mimeType, rawBytes.size.toLong())
        if (validationError != null) {
            return@withContext CompressionResult.Invalid(validationError)
        }

        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return@withContext CompressionResult.DecodeFailed

        compressBitmap(bitmap)
    }

    suspend fun compressAvatarFromBitmap(bitmap: Bitmap): CompressionResult =
        withContext(Dispatchers.IO) {
            compressBitmap(bitmap)
        }

    private fun compressBitmap(source: Bitmap): CompressionResult {
        val scaled = scaleDownIfNeeded(source, MAX_AVATAR_DIMENSION_PX)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        val bytes = out.toByteArray()
        if (scaled !== source) {
            scaled.recycle()
        }
        if (bytes.isEmpty()) return CompressionResult.DecodeFailed
        return CompressionResult.Success(
            CompressedImage(bytes = bytes, mimeType = "image/jpeg")
        )
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longestSide = max(bitmap.width, bitmap.height)
        if (longestSide <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longestSide.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
