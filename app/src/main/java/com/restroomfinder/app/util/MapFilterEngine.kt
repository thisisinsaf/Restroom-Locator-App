package com.restroomfinder.app.util

import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RestroomLocation
import java.util.Calendar

/**
 * Pure Kotlin combinable filter engine for the Map Dashboard.
 * Security invariant: ALWAYS enforces `status == LocationStatus.APPROVED` so pending or rejected
 * restrooms can NEVER be displayed on the public map.
 */
object MapFilterEngine {

    private val HOURS_RANGE_REGEX = Regex(
        "(\\d{1,2}):(\\d{2})(?:\\s*(AM|PM))?\\s*[–-]\\s*(\\d{1,2}):(\\d{2})(?:\\s*(AM|PM))?",
        RegexOption.IGNORE_CASE
    )

    fun isOpenAtMinutes(openingHours: String, currentMinutesOfDay: Int): Boolean {
        val trimmed = openingHours.trim()
        if (trimmed.isEmpty() || trimmed.contains("24", ignoreCase = true)) return true

        val match = HOURS_RANGE_REGEX.find(trimmed) ?: return true
        val startMin = toMinutesOfDay(
            hour = match.groupValues[1].toIntOrNull() ?: return true,
            minute = match.groupValues[2].toIntOrNull() ?: 0,
            ampm = match.groupValues[3]
        )
        val endMin = toMinutesOfDay(
            hour = match.groupValues[4].toIntOrNull() ?: return true,
            minute = match.groupValues[5].toIntOrNull() ?: 0,
            ampm = match.groupValues[6]
        )
        return if (startMin <= endMin) {
            currentMinutesOfDay in startMin..endMin
        } else {
            // Overnight schedule (e.g., 6:00 PM - 2:00 AM or 20:00-04:00)
            currentMinutesOfDay >= startMin || currentMinutesOfDay <= endMin
        }
    }

    private fun toMinutesOfDay(hour: Int, minute: Int, ampm: String): Int {
        val h24 = if (ampm.isBlank()) {
            hour.coerceIn(0, 23)
        } else {
            val h12 = hour % 12
            if (ampm.equals("PM", ignoreCase = true)) h12 + 12 else h12
        }
        return h24 * 60 + minute.coerceIn(0, 59)
    }

    private fun currentLocalMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun filterApproved(
        locations: List<RestroomLocation>,
        filter: LocationFilter,
        currentMinutesOfDay: Int = currentLocalMinutesOfDay()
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

            if (filter.openNowOnly && !isOpenAtMinutes(loc.openingHours, currentMinutesOfDay)) {
                return@filter false
            }

            if (filter.minRating > 0 && loc.avgRating < filter.minRating.toDouble()) {
                return@filter false
            }

            true
        }
    }
}
