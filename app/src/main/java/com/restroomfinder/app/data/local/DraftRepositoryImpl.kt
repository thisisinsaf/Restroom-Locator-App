package com.restroomfinder.app.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.restroomfinder.app.data.local.db.LocationDraftDao
import com.restroomfinder.app.data.local.db.LocationDraftEntity
import com.restroomfinder.app.data.worker.PendingLocationUploadWorker
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationDraft
import com.restroomfinder.app.domain.repository.DraftRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DraftRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val draftDao: LocationDraftDao
) : DraftRepository {

    override suspend fun loadDraft(userId: String): LocationDraft? {
        val entity = draftDao.getById(LocationDraftEntity.draftIdForUser(userId)) ?: return null
        return entity.toDomain()
    }

    override suspend fun saveDraft(draft: LocationDraft) {
        val id = LocationDraftEntity.draftIdForUser(draft.userId)
        draftDao.upsert(draft.toEntity(id = id, syncStatus = LocationDraftEntity.STATUS_DRAFT))
    }

    override suspend fun clearDraft(userId: String) {
        draftDao.deleteById(LocationDraftEntity.draftIdForUser(userId))
    }

    override suspend fun enqueueOfflineSubmission(draft: LocationDraft) {
        val queueId = "queued_${UUID.randomUUID()}"
        draftDao.upsert(
            draft.toEntity(id = queueId, syncStatus = LocationDraftEntity.STATUS_QUEUED_OFFLINE)
        )
        // Clear working draft once moved into the offline upload queue
        clearDraft(draft.userId)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<PendingLocationUploadWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            PendingLocationUploadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun LocationDraftEntity.toDomain(): LocationDraft = LocationDraft(
        id = id,
        userId = userId,
        name = name,
        region = region,
        category = category,
        gender = GenderType.fromWire(genderWire),
        accessibility = accessibilityCsv
            .split(",")
            .filter { it.isNotBlank() }
            .mapNotNull(AccessibilityFeature::fromWire)
            .toSet(),
        features = featuresCsv.split("|").filter { it.isNotBlank() },
        directionsNote = directionsNote,
        address = address,
        lat = lat,
        lng = lng,
        photoPaths = photoPathsCsv.split("|").filter { it.isNotBlank() },
        possibleDuplicateOf = possibleDuplicateOf,
        isQueuedOffline = syncStatus == LocationDraftEntity.STATUS_QUEUED_OFFLINE,
        updatedAt = updatedAt
    )

    private fun LocationDraft.toEntity(id: String, syncStatus: String): LocationDraftEntity =
        LocationDraftEntity(
            id = id,
            userId = userId,
            name = name,
            region = region,
            category = category,
            genderWire = gender.wireValue,
            accessibilityCsv = accessibility.joinToString(",") { it.wireValue },
            featuresCsv = features.joinToString("|"),
            directionsNote = directionsNote,
            address = address,
            lat = lat,
            lng = lng,
            photoPathsCsv = photoPaths.joinToString("|"),
            possibleDuplicateOf = possibleDuplicateOf,
            syncStatus = syncStatus,
            updatedAt = System.currentTimeMillis()
        )
}
