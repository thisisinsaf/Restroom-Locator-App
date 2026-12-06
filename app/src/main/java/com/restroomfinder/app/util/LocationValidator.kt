package com.restroomfinder.app.util

/**
 * Pure Kotlin validator & structured option lists for Add Restroom submissions.
 */
object LocationValidator {

    const val MIN_NAME_LENGTH = 2
    const val MAX_NAME_LENGTH = 100
    const val MAX_PHOTOS = 5

    val DHAKA_REGIONS = listOf(
        "Gulshan",
        "Banani",
        "Badda",
        "Dhanmondi",
        "Uttara",
        "Mirpur",
        "Motijheel",
        "Mohammadpur",
        "Bashundhara",
        "Rampura",
        "Farmgate",
        "Shahbagh",
        "Old Dhaka",
        "Other"
    )

    val CATEGORIES = listOf(
        "Public",
        "Shopping Mall",
        "Park",
        "Mosque",
        "Restaurant / Cafe",
        "Hospital",
        "Bus / Rail Station",
        "Fuel Station",
        "Office / University"
    )

    val COMMON_FEATURES = listOf(
        "Soap",
        "Tissue",
        "Running water",
        "Free entry",
        "Baby changing",
        "Well-lit",
        "Attendant"
    )

    enum class LocationFieldError {
        NAME_REQUIRED,
        NAME_TOO_SHORT,
        NAME_TOO_LONG,
        REGION_REQUIRED,
        CATEGORY_REQUIRED,
        INVALID_COORDINATES
    }

    fun validateName(name: String): LocationFieldError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> LocationFieldError.NAME_REQUIRED
            trimmed.length < MIN_NAME_LENGTH -> LocationFieldError.NAME_TOO_SHORT
            trimmed.length > MAX_NAME_LENGTH -> LocationFieldError.NAME_TOO_LONG
            else -> null
        }
    }

    fun validateRegion(region: String): LocationFieldError? {
        return if (region.trim().isEmpty()) LocationFieldError.REGION_REQUIRED else null
    }

    fun validateCategory(category: String): LocationFieldError? {
        return if (category.trim().isEmpty()) LocationFieldError.CATEGORY_REQUIRED else null
    }

    fun validateCoordinates(lat: Double?, lng: Double?): LocationFieldError? {
        if (lat == null && lng == null) return null // Coordinates are optional
        if (lat == null || lng == null) return LocationFieldError.INVALID_COORDINATES
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) {
            null
        } else {
            LocationFieldError.INVALID_COORDINATES
        }
    }

    fun isFormValid(name: String, region: String, category: String): Boolean {
        return validateName(name) == null &&
            validateRegion(region) == null &&
            validateCategory(category) == null
    }
}
