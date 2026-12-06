package com.restroomfinder.app.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.restroomfinder.app.data.local.db.LocationDraftDao
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.GeoUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File

/**
 * Uploads offline-queued restroom submissions automatically when network connectivity returns.
 */
@HiltWorker
class PendingLocationUploadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val draftDao: LocationDraftDao,
    private val locationRepository: LocationRepository
) : CoroutineWorker(appContext, params) {

    companion object {
        const val UNIQUE_WORK_NAME = "pending_location_upload_work"
    }

    override suspend fun doWork(): Result {
        val queued = draftDao.getQueuedSubmissions()
        if (queued.isEmpty()) return Result.success()

        var anyRetryNeeded = false
        for (item in queued) {
            val photoBytes = item.photoPathsCsv
                .split("|")
                .filter { it.isNotBlank() }
                .mapNotNull { path ->
                    val file = File(path)
                    if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
                }

            val location = RestroomLocation(
                name = item.name,
                region = item.region,
                category = item.category,
                gender = GenderType.fromWire(item.genderWire),
                accessibility = item.accessibilityCsv
                    .split(",")
                    .filter { it.isNotBlank() }
                    .mapNotNull(AccessibilityFeature::fromWire)
                    .toSet(),
                features = item.featuresCsv.split("|").filter { it.isNotBlank() },
                directionsNote = item.directionsNote,
                address = item.address,
                lat = item.lat ?: GeoUtils.DEFAULT_DHAKA_LAT,
                lng = item.lng ?: GeoUtils.DEFAULT_DHAKA_LNG,
                status = LocationStatus.PENDING,
                possibleDuplicateOf = item.possibleDuplicateOf,
                submittedBy = item.userId
            )

            when (locationRepository.submitLocation(location, photoBytes)) {
                is AppResult.Success -> {
                    draftDao.deleteById(item.id)
                }
                is AppResult.Error -> {
                    anyRetryNeeded = true
                }
            }
        }

        return if (anyRetryNeeded) Result.retry() else Result.success()
    }
}
