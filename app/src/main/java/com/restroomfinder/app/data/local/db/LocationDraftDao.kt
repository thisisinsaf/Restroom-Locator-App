package com.restroomfinder.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDraftDao {

    @Query("SELECT * FROM location_drafts WHERE id = :draftId LIMIT 1")
    suspend fun getById(draftId: String): LocationDraftEntity?

    @Query("SELECT * FROM location_drafts WHERE id = :draftId LIMIT 1")
    fun observeById(draftId: String): Flow<LocationDraftEntity?>

    @Query("SELECT * FROM location_drafts WHERE syncStatus = 'QUEUED_OFFLINE' ORDER BY updatedAt ASC")
    suspend fun getQueuedSubmissions(): List<LocationDraftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocationDraftEntity)

    @Query("DELETE FROM location_drafts WHERE id = :draftId")
    suspend fun deleteById(draftId: String)
}
