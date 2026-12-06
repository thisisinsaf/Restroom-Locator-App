package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface LocationRepository {
    /** Emits ONLY approved locations (`status == APPROVED`) for public map display. */
    fun observeApprovedLocations(): Flow<List<RestroomLocation>>

    fun observeLocationById(locationId: String): Flow<RestroomLocation?>

    fun observeLocationRatings(locationId: String): Flow<List<Rating>>

    suspend fun getUserRating(locationId: String, uid: String): Rating?

    /** Submits a new location with `status = PENDING`. */
    suspend fun submitLocation(
        location: RestroomLocation,
        compressedPhotos: List<ByteArray>
    ): AppResult<String>

    /** Finds potential duplicates (~50m with matching/similar name or identical coordinates). */
    suspend fun findPotentialDuplicates(
        name: String,
        lat: Double,
        lng: Double
    ): List<RestroomLocation>

    /** One rating per user per location (`locations/{id}/ratings/{uid}`). */
    suspend fun submitOrUpdateRating(
        locationId: String,
        uid: String,
        stars: Int,
        comment: String
    ): AppResult<Unit>

    suspend fun submitReport(
        locationId: String,
        uid: String,
        issueType: ReportIssueType,
        description: String
    ): AppResult<Unit>

    /** Fetches an in-app walking route polyline & step instructions via Mapbox Directions API v5. */
    suspend fun getWalkingRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double
    ): AppResult<WalkingRoute>
}
