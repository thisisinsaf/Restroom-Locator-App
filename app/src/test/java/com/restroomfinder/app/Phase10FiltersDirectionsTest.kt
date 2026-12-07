package com.restroomfinder.app

import app.cash.turbine.test
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.ui.map.DhakaStartPoints
import com.restroomfinder.app.ui.map.MapDashboardViewModel
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.MapFilterEngine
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase10FiltersDirectionsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val sampleLocations = listOf(
        RestroomLocation(
            id = "loc_mall_female_wheelchair",
            name = "Gulshan Pink City Mall",
            region = "Gulshan",
            category = "Mall",
            gender = GenderType.FEMALE,
            accessibility = setOf(
                AccessibilityFeature.WHEELCHAIR_ACCESS,
                AccessibilityFeature.STEP_FREE_ENTRANCE,
                AccessibilityFeature.GRAB_BARS
            ),
            openingHours = "10:00-22:00",
            lat = 23.7946,
            lng = 90.4143,
            status = LocationStatus.APPROVED,
            avgRating = 4.7
        ),
        RestroomLocation(
            id = "loc_hospital_247",
            name = "Banani Care Hospital",
            region = "Banani",
            category = "Hospital",
            gender = GenderType.UNISEX,
            accessibility = setOf(
                AccessibilityFeature.WHEELCHAIR_ACCESS,
                AccessibilityFeature.WIDE_DOOR,
                AccessibilityFeature.ACCESSIBLE_STALL
            ),
            openingHours = "24/7",
            lat = 23.7937,
            lng = 90.4066,
            status = LocationStatus.APPROVED,
            avgRating = 4.2
        ),
        RestroomLocation(
            id = "loc_public_low_rating",
            name = "Badda Market Restroom",
            region = "Badda",
            category = "Public",
            gender = GenderType.MALE,
            accessibility = emptySet(),
            openingHours = "07:00-20:00",
            lat = 23.7806,
            lng = 90.4254,
            status = LocationStatus.APPROVED,
            avgRating = 2.8
        )
    )

    private class RecordingLocationRepository(items: List<RestroomLocation>) : LocationRepository {
        private val flow = MutableStateFlow(items)
        val recordedRouteOrigins = mutableListOf<Pair<Double, Double>>()
        val recordedReports = mutableListOf<Triple<String, ReportIssueType, String>>()

        override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = flow
        override fun observeLocationById(locationId: String): Flow<RestroomLocation?> =
            flowOf(flow.value.firstOrNull { it.id == locationId })
        override fun observeLocationRatings(locationId: String): Flow<List<Rating>> = flowOf(emptyList())
        override suspend fun getUserRating(locationId: String, uid: String): Rating? = null

        override suspend fun getWalkingRoute(
            originLat: Double,
            originLng: Double,
            destLat: Double,
            destLng: Double
        ): AppResult<WalkingRoute> {
            recordedRouteOrigins += (originLat to originLng)
            return AppResult.Success(
                WalkingRoute(
                    coordinates = listOf(originLat to originLng, destLat to destLng),
                    distanceMeters = 520.0,
                    durationSeconds = 380.0,
                    steps = listOf("Head north on Gulshan Ave", "Turn right into Pink City")
                )
            )
        }

        override suspend fun submitLocation(
            location: RestroomLocation,
            compressedPhotos: List<ByteArray>
        ): AppResult<String> = AppResult.Success("id")

        override suspend fun findPotentialDuplicates(
            name: String,
            lat: Double,
            lng: Double
        ): List<RestroomLocation> = emptyList()

        override suspend fun submitOrUpdateRating(
            locationId: String,
            uid: String,
            stars: Int,
            comment: String
        ): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun submitReport(
            locationId: String,
            uid: String,
            issueType: ReportIssueType,
            description: String
        ): AppResult<Unit> {
            recordedReports += Triple(locationId, issueType, description)
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun combinableFilters_narrowByGenderAccessibilityCategoryAndMinRating() {
        val filter = LocationFilter(
            selectedGenders = setOf(GenderType.FEMALE, GenderType.UNISEX),
            requiredAccessibility = setOf(
                AccessibilityFeature.WHEELCHAIR_ACCESS,
                AccessibilityFeature.GRAB_BARS
            ),
            category = "Mall",
            minRating = 4
        )
        val result = MapFilterEngine.filterApproved(sampleLocations, filter)
        assertEquals(1, result.size)
        assertEquals("loc_mall_female_wheelchair", result.first().id)
    }

    @Test
    fun openNowFilter_handles247StandardAndOvernightHours() {
        assertTrue(MapFilterEngine.isOpenAtMinutes("24/7", 3 * 60))
        assertTrue(MapFilterEngine.isOpenAtMinutes("10:00-22:00", 14 * 60))
        assertFalse(MapFilterEngine.isOpenAtMinutes("10:00-22:00", 23 * 60))
        assertTrue(MapFilterEngine.isOpenAtMinutes("20:00-04:00", 2 * 60))
        assertFalse(MapFilterEngine.isOpenAtMinutes("20:00-04:00", 12 * 60))

        val atMidnight = MapFilterEngine.filterApproved(
            locations = sampleLocations,
            filter = LocationFilter(openNowOnly = true),
            currentMinutesOfDay = 0
        )
        assertEquals(listOf("loc_hospital_247"), atMidnight.map { it.id })
    }

    @Test
    fun manualStartPointFallback_usedWhenGpsUnavailableAndReloadsActiveRoute() = runTest {
        val repo = RecordingLocationRepository(sampleLocations)
        val vm = MapDashboardViewModel(repo)

        val dhanmondi = DhakaStartPoints.presets.first { it.label.contains("Dhanmondi") }
        val uttara = DhakaStartPoints.presets.first { it.label.contains("Uttara") }
        val destination = sampleLocations.first()

        vm.uiState.test {
            awaitItem() // initial
            vm.setManualStartPoint(dhanmondi)
            vm.loadInAppWalkingRoute(destination)
            val loaded = expectMostRecentItem()
            assertNotNull(loaded.activeWalkingRoute)
            assertEquals(destination.name, loaded.routeDestinationName)
            assertEquals(dhanmondi.lat to dhanmondi.lng, repo.recordedRouteOrigins.last())

            // Changing manual start point while route is active reloads route from new origin
            vm.setManualStartPoint(uttara)
            expectMostRecentItem()
            assertEquals(uttara.lat to uttara.lng, repo.recordedRouteOrigins.last())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun flagIncorrectAccessibility_submitsWrongInfoReportAndSetsConfirmation() = runTest {
        val repo = RecordingLocationRepository(sampleLocations)
        val vm = MapDashboardViewModel(repo)

        vm.uiState.test {
            awaitItem()
            vm.flagIncorrectAccessibility(
                locationId = "loc_mall_female_wheelchair",
                userId = "user_42",
                feature = AccessibilityFeature.GRAB_BARS,
                note = "Grab bar is detached"
            )
            val updated = expectMostRecentItem()
            assertTrue(updated.accessibilityFlagSubmitted)
            assertEquals(1, repo.recordedReports.size)
            val (locId, issueType, desc) = repo.recordedReports.first()
            assertEquals("loc_mall_female_wheelchair", locId)
            assertEquals(ReportIssueType.WRONG_INFO, issueType)
            assertTrue(desc.contains(AccessibilityFeature.GRAB_BARS.wireValue))
            assertTrue(desc.contains("Grab bar is detached"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun activeFilterCountAndClearFilters_trackAndResetAllFilters() = runTest {
        val repo = RecordingLocationRepository(sampleLocations)
        val vm = MapDashboardViewModel(repo)

        vm.uiState.test {
            awaitItem()
            vm.toggleFemaleFilter()
            vm.toggleAccessibilitySubOption(AccessibilityFeature.WHEELCHAIR_ACCESS)
            vm.selectCategoryFilter("Mall")
            vm.toggleOpenNowFilter()
            vm.setMinRatingFilter(4)

            val filtered = expectMostRecentItem()
            assertEquals(5, filtered.activeFilterCount)

            vm.clearFilters()
            val cleared = expectMostRecentItem()
            assertEquals(0, cleared.activeFilterCount)
            assertEquals(3, cleared.locations.size)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
