package com.restroomfinder.app.domain.model

data class LocationDraft(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val region: String = "",
    val category: String = "",
    val gender: GenderType = GenderType.UNISEX,
    val accessibility: Set<AccessibilityFeature> = emptySet(),
    val features: List<String> = emptyList(),
    val directionsNote: String = "",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val photoPaths: List<String> = emptyList(),
    val possibleDuplicateOf: String? = null,
    val isQueuedOffline: Boolean = false,
    val updatedAt: Long = 0L
)
