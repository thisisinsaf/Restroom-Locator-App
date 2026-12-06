package com.restroomfinder.app.util

import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RestroomLocation

/**
 * Pure Kotlin filter engine for the Map Dashboard.
 * Security invariant: ALWAYS enforces `status == LocationStatus.APPROVED` so pending or rejected
 * restrooms can NEVER be displayed on the public map.
 */
object MapFilterEngine {

    fun filterApproved(
        locations: List<RestroomLocation>,
        filter: LocationFilter
    ): List<RestroomLocation> {
        val query = filter.query.trim().lowercase()

        return locations.filter { loc ->
            if (loc.status != LocationStatus.APPROVED) return@filter false

            if (query.isNotEmpty()) {
                val matchesText = loc.name.lowercase().contains(query) ||
                    loc.region.lowercase().contains(query) ||
                    loc.category.lowercase().contains(query) ||
                    loc.address.lowercase().contains(query)
                if (!matchesText) return@filter false
            }

            if (filter.femaleFriendlyOnly) {
                if (loc.gender != GenderType.FEMALE && loc.gender != GenderType.UNISEX) {
                    return@filter false
                }
            }

            if (filter.selectedGenders.isNotEmpty() && loc.gender !in filter.selectedGenders) {
                return@filter false
            }

            if (filter.accessibleOnly && loc.accessibility.isEmpty()) {
                return@filter false
            }

            if (filter.requiredAccessibility.isNotEmpty() &&
                !loc.accessibility.containsAll(filter.requiredAccessibility)
            ) {
                return@filter false
            }

            if (!filter.category.isNullOrBlank() &&
                !loc.category.equals(filter.category, ignoreCase = true)
            ) {
                return@filter false
            }

            if (filter.minRating > 0 && loc.avgRating < filter.minRating.toDouble()) {
                return@filter false
            }

            true
        }
    }
}
