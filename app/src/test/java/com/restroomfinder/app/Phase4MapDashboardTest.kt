package com.restroomfinder.app

import app.cash.turbine.test
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.MapStyleOption
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.ui.map.MapDashboardViewModel
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.GeoUtils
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase4MapDashboardTest {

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
            id = "approved_female_acc",
            name = "Gulshan Female Accessible",
            region = "Gulshan",
            category = "Mall",
            gender = GenderType.FEMALE,
            accessibility = setOf(AccessibilityFeature.WHEELCHAIR_ACCESS),
            lat = 23.7946,
            lng = 90.4143,
            status = LocationStatus.APPROVED,
            avgRating = 4.6
        ),
        RestroomLocation(
            id = "approved_male",
            name = "Badda Public Restroom",
            region = "Badda",
            category = "Public",
            gender = GenderType.MALE,
            accessibility = emptySet(),
            lat = 23.7806,
            lng = 90.4254,
            status = LocationStatus.APPROVED,
            avgRating = 3.5
        ),
        RestroomLocation(
            id = "pending_hidden",
            name = "Pending Spot",
            region = "Gulshan",
            gender = GenderType.FEMALE,
            lat = 23.7925,
            lng = 90.4078,
            status = LocationStatus.PENDING
        ),
        RestroomLocation(
            id = "rejected_hidden",
            name = "Rejected Spot",
            region = "Gulshan",
            gender = GenderType.UNISEX,
            lat = 23.7925,
            lng = 90.4078,
            status = LocationStatus.REJECTED
        )
    )

    private class FakeLocationRepository(items: List<RestroomLocation>) : LocationRepository {
        private val flow = MutableStateFlow(items)
        override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = flow
        override fun observeLocationById(locationId: String): Flow<RestroomLocation?> =
            flowOf(flow.value.firstOrNull { it.id == locationId })
        override fun observeLocationRatings(locationId: String): Flow<List<Rating>> = flowOf(emptyList())
        override suspend fun getUserRating(locationId: String, uid: String): Rating? = null
        override suspend fun submitLocation(location: RestroomLocation, compressedPhotos: List<ByteArray>): AppResult<String> = AppResult.Success("new")
        override suspend fun findPotentialDuplicates(name: String, lat: Double, lng: Double): List<RestroomLocation> = emptyList()
        override suspend fun submitOrUpdateRating(locationId: String, uid: String, stars: Int, comment: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun submitReport(locationId: String, uid: String, issueType: ReportIssueType, description: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getWalkingRoute(originLat: Double, originLng: Double, destLat: Double, destLng: Double): AppResult<WalkingRoute> =
            AppResult.Success(
                WalkingRoute(
                    coordinates = listOf(originLat to originLng, destLat to destLng),
                    distanceMeters = 320.0,
                    durationSeconds = 240.0,
                    steps = listOf("Head north on Gulshan Ave")
                )
            )
    }

    @Test
    fun `MapFilterEngine never emits pending or rejected locations and filters female and accessible correctly`() {
        val all = MapFilterEngine.filterApproved(sampleLocations, LocationFilter())
        assertEquals(2, all.size)
        assertTrue(all.all { it.status == LocationStatus.APPROVED })

        val femaleOnly = MapFilterEngine.filterApproved(sampleLocations, LocationFilter(femaleFriendlyOnly = true))
        assertEquals(listOf("approved_female_acc"), femaleOnly.map { it.id })

        val accessibleOnly = MapFilterEngine.filterApproved(sampleLocations, LocationFilter(accessibleOnly = true))
        assertEquals(listOf("approved_female_acc"), accessibleOnly.map { it.id })

        val searchBadda = MapFilterEngine.filterApproved(sampleLocations, LocationFilter(query = "badda"))
        assertEquals(listOf("approved_male"), searchBadda.map { it.id })
    }

    @Test
    fun `GeoUtils calculates distance, walking minutes, formatting, and nearest location`() {
        val approved = sampleLocations.filter { it.status == LocationStatus.APPROVED }
        val nearestToBadda = GeoUtils.findNearest(23.7810, 90.4250, approved)
        assertEquals("approved_male", nearestToBadda?.id)

        assertEquals("450 m", GeoUtils.formatDistance(450.0))
        assertEquals("1.5 km", GeoUtils.formatDistance(1500.0))
        assertEquals(5, GeoUtils.estimateWalkingMinutes(400.0))
    }

    @Test
    fun `MapDashboardViewModel switches Streets and Satellite without losing markers and loads walking route`() = runTest {
        val vm = MapDashboardViewModel(FakeLocationRepository(sampleLocations))

        vm.uiState.test {
            val initial = awaitItem()
            assertEquals(2, initial.locations.size)
            assertEquals(MapStyleOption.STREETS, initial.mapStyle)

            // Style switch preserves exact approved locations
            vm.setMapStyle(MapStyleOption.SATELLITE)
            val sat = awaitItem()
            assertEquals(MapStyleOption.SATELLITE, sat.mapStyle)
            assertEquals(2, sat.locations.size)

            // Nearest restroom selection + in-app walking route
            val nearest = vm.selectNearestRestroom()
            assertNotNull(nearest)
            val withSelected = awaitItem()
            assertEquals(nearest?.id, withSelected.selectedLocation?.id)

            vm.loadInAppWalkingRoute(nearest!!)
            val withRoute = awaitItem()
            assertNotNull(withRoute.activeWalkingRoute)
            assertEquals(320.0, withRoute.activeWalkingRoute?.distanceMeters ?: 0.0, 0.1)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
