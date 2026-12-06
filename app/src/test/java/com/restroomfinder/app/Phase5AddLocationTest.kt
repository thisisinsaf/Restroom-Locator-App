package com.restroomfinder.app

import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationDraft
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.DraftRepository
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.ui.add.AddLocationViewModel
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.LocationValidator
import com.restroomfinder.app.util.LocationValidator.LocationFieldError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase5AddLocationTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeDraftRepository : DraftRepository {
        val drafts = mutableMapOf<String, LocationDraft>()
        val offlineQueue = mutableListOf<LocationDraft>()

        override suspend fun loadDraft(userId: String): LocationDraft? = drafts[userId]
        override suspend fun saveDraft(draft: LocationDraft) {
            drafts[draft.userId] = draft
        }
        override suspend fun clearDraft(userId: String) {
            drafts.remove(userId)
        }
        override suspend fun enqueueOfflineSubmission(draft: LocationDraft) {
            offlineQueue.add(draft.copy(isQueuedOffline = true))
            drafts.remove(draft.userId)
        }
    }

    private class FakeLocationRepository(
        private val duplicatesToReturn: List<RestroomLocation> = emptyList()
    ) : LocationRepository {
        val submitted = mutableListOf<RestroomLocation>()

        override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = flowOf(emptyList())
        override fun observeLocationById(locationId: String): Flow<RestroomLocation?> = flowOf(null)
        override fun observeLocationRatings(locationId: String): Flow<List<Rating>> = flowOf(emptyList())
        override suspend fun getUserRating(locationId: String, uid: String): Rating? = null
        override suspend fun submitLocation(
            location: RestroomLocation,
            compressedPhotos: List<ByteArray>
        ): AppResult<String> {
            submitted.add(location)
            return AppResult.Success("loc_${submitted.size}")
        }
        override suspend fun findPotentialDuplicates(name: String, lat: Double, lng: Double): List<RestroomLocation> =
            duplicatesToReturn
        override suspend fun submitOrUpdateRating(locationId: String, uid: String, stars: Int, comment: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun submitReport(locationId: String, uid: String, issueType: ReportIssueType, description: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getWalkingRoute(originLat: Double, originLng: Double, destLat: Double, destLng: Double): AppResult<WalkingRoute> =
            AppResult.Error("unused")
    }

    @Test
    fun `LocationValidator enforces required name, region, category and optional coordinate bounds`() {
        assertEquals(LocationFieldError.NAME_REQUIRED, LocationValidator.validateName(""))
        assertEquals(LocationFieldError.NAME_TOO_SHORT, LocationValidator.validateName("A"))
        assertNull(LocationValidator.validateName("Gulshan Circle WC"))

        assertEquals(LocationFieldError.REGION_REQUIRED, LocationValidator.validateRegion(""))
        assertEquals(LocationFieldError.CATEGORY_REQUIRED, LocationValidator.validateCategory(""))
        assertTrue(LocationValidator.isFormValid("Gulshan Circle WC", "Gulshan", "Public"))
        assertFalse(LocationValidator.isFormValid("", "Gulshan", "Public"))

        assertNull(LocationValidator.validateCoordinates(null, null))
        assertNull(LocationValidator.validateCoordinates(23.79, 90.41))
        assertEquals(LocationFieldError.INVALID_COORDINATES, LocationValidator.validateCoordinates(99.0, 90.41))
    }

    @Test
    fun `Draft autosaves and restores after simulated app restart`() = runTest {
        val draftRepo = FakeDraftRepository()
        val locRepo = FakeLocationRepository()

        val vm1 = AddLocationViewModel(locRepo, draftRepo)
        vm1.initializeForUser("u1")
        vm1.onNameChanged("Banani Park Restroom")
        vm1.onRegionSelected("Banani")
        vm1.onCategorySelected("Park")
        vm1.onGenderSelected(GenderType.FEMALE)
        vm1.onToggleAccessibility(AccessibilityFeature.WHEELCHAIR_ACCESS)
        vm1.onCoordinatesUpdated(23.7937, 90.4066)

        // Simulate app closure and reopen with a fresh ViewModel
        val vm2 = AddLocationViewModel(locRepo, draftRepo)
        vm2.initializeForUser("u1")

        assertTrue(vm2.uiState.value.draftRestored)
        assertEquals("Banani Park Restroom", vm2.uiState.value.name)
        assertEquals("Banani", vm2.uiState.value.region)
        assertEquals("Park", vm2.uiState.value.category)
        assertEquals(GenderType.FEMALE, vm2.uiState.value.gender)
        assertTrue(AccessibilityFeature.WHEELCHAIR_ACCESS in vm2.uiState.value.accessibility)
        assertTrue(vm2.uiState.value.canSubmit)
    }

    @Test
    fun `Duplicate detection warns user and flags submission as pending with possibleDuplicateOf`() = runTest {
        val nearby = RestroomLocation(id = "existing_1", name = "Gulshan Park WC", status = LocationStatus.APPROVED)
        val draftRepo = FakeDraftRepository()
        val locRepo = FakeLocationRepository(duplicatesToReturn = listOf(nearby))
        val vm = AddLocationViewModel(locRepo, draftRepo)

        vm.initializeForUser("u1")
        vm.onNameChanged("Gulshan Park WC")
        vm.onRegionSelected("Gulshan")
        vm.onCategorySelected("Park")

        vm.submit(submitterName = "Insaf", isOnline = true)
        assertNotNull(vm.uiState.value.duplicateWarning)
        assertEquals(0, locRepo.submitted.size)

        // User confirms submitting anyway (flagged for reviewers)
        vm.confirmSubmitWithDuplicate(submitterName = "Insaf")
        assertTrue(vm.uiState.value.submittedSuccess)
        assertEquals(1, locRepo.submitted.size)
        val saved = locRepo.submitted.first()
        assertEquals(LocationStatus.PENDING, saved.status)
        assertEquals("existing_1", saved.possibleDuplicateOf)
        assertEquals("Gulshan", saved.region)
        assertEquals("Park", saved.category)
        assertNull(draftRepo.loadDraft("u1"))
    }

    @Test
    fun `Offline submission queues in DraftRepository and clears active draft`() = runTest {
        val draftRepo = FakeDraftRepository()
        val locRepo = FakeLocationRepository()
        val vm = AddLocationViewModel(locRepo, draftRepo)

        vm.initializeForUser("u1")
        vm.onNameChanged("Badda Mosque Washroom")
        vm.onRegionSelected("Badda")
        vm.onCategorySelected("Mosque")

        vm.submit(submitterName = "Insaf", isOnline = false)

        assertTrue(vm.uiState.value.queuedOfflineSuccess)
        assertEquals(1, draftRepo.offlineQueue.size)
        assertEquals("Badda Mosque Washroom", draftRepo.offlineQueue.first().name)
        assertNull(draftRepo.loadDraft("u1"))
    }
}
