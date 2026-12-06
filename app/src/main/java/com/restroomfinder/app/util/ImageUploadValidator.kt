package com.restroomfinder.app.util

/**
 * Pure Kotlin validator for avatar & restroom photo uploads (type + byte size limits).
 */
object ImageUploadValidator {

    const val MAX_AVATAR_RAW_BYTES: Long = 5L * 1024L * 1024L // 5 MB
    const val MAX_AVATAR_COMPRESSED_BYTES: Long = 512L * 1024L // 512 KB

    val ALLOWED_MIME_TYPES: Set<String> = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png"
    )

    enum class ImageValidationError {
        UNSUPPORTED_TYPE,
        FILE_TOO_LARGE,
        EMPTY_IMAGE
    }

    fun validateAvatar(mimeType: String?, sizeBytes: Long): ImageValidationError? {
        if (sizeBytes <= 0L) return ImageValidationError.EMPTY_IMAGE
        val normalizedMime = mimeType?.trim()?.lowercase()
        if (normalizedMime !in ALLOWED_MIME_TYPES) {
            return ImageValidationError.UNSUPPORTED_TYPE
        }
        if (sizeBytes > MAX_AVATAR_RAW_BYTES) {
            return ImageValidationError.FILE_TOO_LARGE
        }
        return null
    }
}
