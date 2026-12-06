package com.restroomfinder.app

import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.Report
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.ui.map.MapDashboardViewModel
import com.restroomfinder.app.ui.report.ReportViewModel
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase6RateReportTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeRateReportLocationRepository : LocationRepository {
        // Keyed by (locationId, uid) to mirror Firestore `locations/{id}/ratings/{uid}`
        val ratingsMap = mutableMapOf<Pair<String, String>, Rating>()
        val reports = mutableListOf<Report>()
        val locationsFlow = MutableStateFlow(
            listOf(
                RestroomLocation(
                    id = "loc_1",
                    name = "Gulshan Circle WC",
                    status = LocationStatus.APPROVED,
                    avgRating = 0.0,
                    ratingCount = 0
                )
            )
        )

        override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = locationsFlow
        override fun observeLocationById(locationId: String): Flow<RestroomLocation?> =
            flowOf(locationsFlow.value.firstOrNull { it.id == locationId })
        override fun observeLocationRatings(locationId: String): Flow<List<Rating>> =
            flowOf(ratingsMap.values.filter { it.locationId == locationId })

        override suspend fun getUserRating(locationId: String, uid: String): Rating? =
            ratingsMap[locationId to uid]

        override suspend fun submitLocation(location: RestroomLocation, compressedPhotos: List<ByteArray>): AppResult<String> =
            AppResult.Success("loc_new")

        override suspend fun findPotentialDuplicates(name: String, lat: Double, lng: Double): List<RestroomLocation> =
            emptyList()

        override suspend fun submitOrUpdateRating(
            locationId: String,
            uid: String,
            stars: Int,
            comment: String
        ): AppResult<Unit> {
            ratingsMap[locationId to uid] = Rating(
                locationId = locationId,
                userId = uid,
                stars = stars,
                comment = comment
            )
            // Simulate server-side Cloud Function `onRatingWritten` recalculation
            val forLocation = ratingsMap.values.filter { it.locationId == locationId }
            val avg = forLocation.map { it.stars }.average()
            locationsFlow.value = locationsFlow.value.map { loc ->
                if (loc.id == locationId) loc.copy(avgRating = avg, ratingCount = forLocation.size) else loc
            }
            return AppResult.Success(Unit)
        }

        override suspend fun submitReport(
            locationId: String,
            uid: String,
            issueType: ReportIssueType,
            description: String
        ): AppResult<Unit> {
            reports.add(
                Report(
                    id = "rep_${reports.size + 1}",
                    locationId = locationId,
                    reportedBy = uid,
                    type = issueType,
                    description = description
                )
            )
            return AppResult.Success(Unit)
        }

        override suspend fun getWalkingRoute(originLat: Double, originLng: Double, destLat: Double, destLng: Double): AppResult<WalkingRoute> =
            AppResult.Error("unused")
    }

    @Test
    fun `User can only hold one rating per location and second rating updates existing average`() = runTest {
        val repo = FakeRateReportLocationRepository()
        val vm = MapDashboardViewModel(repo)
        val loc = repo.locationsFlow.value.first()

        // First rating by u1: 3 stars
        vm.openRateSheet(loc, "u1")
        assertNull(vm.rateDialogState.value?.existingStars)
        vm.onRateStarsSelected(3)
        vm.onRateCommentChanged("Decent")
        vm.submitRating("u1")

        assertEquals(1, repo.ratingsMap.size)
        assertEquals(3.0, repo.locationsFlow.value.first().avgRating, 0.01)
        assertEquals(1, repo.locationsFlow.value.first().ratingCount)

        // Second rating by same user u1: updates to 5 stars (count stays 1!)
        vm.openRateSheet(loc, "u1")
        assertEquals(3, vm.rateDialogState.value?.existingStars)
        vm.onRateStarsSelected(5)
        vm.submitRating("u1")

        assertEquals(1, repo.ratingsMap.size)
        assertEquals(5.0, repo.locationsFlow.value.first().avgRating, 0.01)
        assertEquals(1, repo.locationsFlow.value.first().ratingCount)

        // Different user u2 rates 3 stars -> average becomes 4.0 across 2 ratings
        vm.openRateSheet(loc, "u2")
        vm.onRateStarsSelected(3)
        vm.submitRating("u2")

        assertEquals(2, repo.ratingsMap.size)
        assertEquals(4.0, repo.locationsFlow.value.first().avgRating, 0.01)
        assertEquals(2, repo.locationsFlow.value.first().ratingCount)
    }

    @Test
    fun `ReportViewModel requires description for Other and submits reports cleanly`() = runTest {
        val repo = FakeRateReportLocationRepository()
        val vm = ReportViewModel(repo)

        // Other without description is blocked
        vm.onIssueTypeSelected(ReportIssueType.OTHER)
        vm.submitReport("loc_1", "u1")
        assertTrue(vm.uiState.value.descriptionRequiredError)
        assertFalse(vm.uiState.value.submittedSuccess)
        assertEquals(0, repo.reports.size)

        // Adding description allows submission
        vm.onDescriptionChanged("Door lock is broken")
        vm.submitReport("loc_1", "u1")
        assertTrue(vm.uiState.value.submittedSuccess)
        assertEquals(1, repo.reports.size)
        assertEquals(ReportIssueType.OTHER, repo.reports.first().type)
        assertEquals("Door lock is broken", repo.reports.first().description)
    }
}
