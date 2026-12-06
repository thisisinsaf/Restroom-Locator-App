package com.restroomfinder.app.util

import com.restroomfinder.app.domain.model.RestroomLocation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geographic helpers for distance, walking ETA, and nearest-restroom lookup.
 */
object GeoUtils {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val WALKING_SPEED_METERS_PER_MIN = 80.0

    // Default map center: Gulshan / Dhaka, Bangladesh
    const val DEFAULT_DHAKA_LAT = 23.7925
    const val DEFAULT_DHAKA_LNG = 90.4078

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun estimateWalkingMinutes(distanceMeters: Double): Int {
        if (distanceMeters <= 0.0) return 1
        return (distanceMeters / WALKING_SPEED_METERS_PER_MIN).roundToInt().coerceAtLeast(1)
    }

    fun formatDistance(distanceMeters: Double): String {
        return if (distanceMeters < 1000.0) {
            "${distanceMeters.roundToInt()} m"
        } else {
            val km = distanceMeters / 1000.0
            String.format("%.1f km", km)
        }
    }

    fun findNearest(
        originLat: Double,
        originLng: Double,
        locations: List<RestroomLocation>
    ): RestroomLocation? {
        return locations.minByOrNull { loc ->
            distanceMeters(originLat, originLng, loc.lat, loc.lng)
        }
    }
}
