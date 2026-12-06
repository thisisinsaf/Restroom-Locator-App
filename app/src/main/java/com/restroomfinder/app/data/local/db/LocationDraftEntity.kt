package com.restroomfinder.app.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "location_drafts")
data class LocationDraftEntity(
    @PrimaryKey
    val id: String,
    val userId: String,
    val name: String,
    val region: String,
    val category: String,
    val genderWire: String,
    val accessibilityCsv: String,
    val featuresCsv: String,
    val directionsNote: String,
    val address: String,
    val lat: Double?,
    val lng: Double?,
    val photoPathsCsv: String,
    val possibleDuplicateOf: String?,
    val syncStatus: String, // "DRAFT" or "QUEUED_OFFLINE"
    val updatedAt: Long
) {
    companion object {
        const val STATUS_DRAFT = "DRAFT"
        const val STATUS_QUEUED_OFFLINE = "QUEUED_OFFLINE"
        fun draftIdForUser(userId: String): String = "draft_$userId"
    }
}
