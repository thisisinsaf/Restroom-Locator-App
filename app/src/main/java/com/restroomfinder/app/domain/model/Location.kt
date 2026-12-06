package com.restroomfinder.app.domain.model

enum class GenderType(val wireValue: String) {
    MALE("male"),
    FEMALE("female"),
    UNISEX("unisex"),
    FAMILY("family");

    companion object {
        fun fromWire(value: String?): GenderType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: UNISEX
    }
}

enum class AccessibilityFeature(val wireValue: String) {
    WHEELCHAIR_ACCESS("wheelchair_access"),
    STEP_FREE_ENTRANCE("step_free_entrance"),
    GRAB_BARS("grab_bars"),
    WIDE_DOOR("wide_door"),
    ACCESSIBLE_STALL("accessible_stall");

    companion object {
        fun fromWire(value: String): AccessibilityFeature? =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
    }
}

enum class LocationStatus(val wireValue: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected");

    companion object {
        fun fromWire(value: String?): LocationStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: PENDING
    }
}

enum class MapStyleOption {
    STREETS,
    SATELLITE
}

data class RestroomLocation(
    val id: String = "",
    val name: String = "",
    val region: String = "",
    val category: String = "",
    val gender: GenderType = GenderType.UNISEX,
    val accessibility: Set<AccessibilityFeature> = emptySet(),
    val features: List<String> = emptyList(),
    val directionsNote: String = "",
    val address: String = "",
    val openingHours: String = "",
    val isFree: Boolean = true,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val geohash: String = "",
    val photos: List<String> = emptyList(),
    val status: LocationStatus = LocationStatus.PENDING,
    val possibleDuplicateOf: String? = null,
    val submittedBy: String = "",
    val submitterName: String = "",
    val approveVoters: List<String> = emptyList(),
    val rejectVoters: List<String> = emptyList(),
    val avgRating: Double = 0.0,
    val ratingCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class LocationFilter(
    val query: String = "",
    val femaleFriendlyOnly: Boolean = false,
    val accessibleOnly: Boolean = false,
    val requiredAccessibility: Set<AccessibilityFeature> = emptySet(),
    val selectedGenders: Set<GenderType> = emptySet(),
    val category: String? = null,
    val openNowOnly: Boolean = false,
    val minRating: Int = 0
)

/**
 * Represents an in-app walking route returned by Mapbox Directions API v5.
 * Each coordinate pair is (latitude, longitude).
 */
data class WalkingRoute(
    val coordinates: List<Pair<Double, Double>>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val steps: List<String> = emptyList()
)
