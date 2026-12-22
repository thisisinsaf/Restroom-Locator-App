package com.restroomfinder.app

import app.cash.turbine.test

import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.domain.repository.UserRepository
import com.restroomfinder.app.ui.profile.ProfileViewModel
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator.ValidationError
import com.restroomfinder.app.util.ImageUploadValidator
import com.restroomfinder.app.util.ImageUploadValidator.ImageValidationError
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
class Phase3ProfileTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeUserRepository(
        initialUser: User,
        private val contributionsFlow: Flow<List<RestroomLocation>> = flowOf(emptyList())
    ) : UserRepository {
        private val userState = MutableStateFlow<User?>(initialUser)
        var updateCalls = 0
            private set
        var contributionSubscribeCalls = 0
            private set

        override fun observeUserProfile(uid: String): Flow<User?> = userState
        override fun observeUserContributions(uid: String): Flow<List<RestroomLocation>> {
            contributionSubscribeCalls++
            return contributionsFlow
        }

        override suspend fun updateProfile(uid: String, name: String): AppResult<Unit> {
            updateCalls++
            userState.value = userState.value?.copy(name = name)
            return AppResult.Success(Unit)
        }

        override suspend fun uploadAvatar(
            uid: String,
            compressedImageBytes: ByteArray,
            mimeType: String
        ): AppResult<String> {
            val url = "https://storage.example.com/avatars/$uid/avatar.jpg"
            userState.value = userState.value?.copy(avatarUrl = url)
            return AppResult.Success(url)
        }

        override suspend fun removeAvatar(uid: String): AppResult<Unit> {
            userState.value = userState.value?.copy(avatarUrl = null)
            return AppResult.Success(Unit)
        }

        override suspend fun updateFcmToken(uid: String, token: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class StubAuthRepo(user: User) : AuthRepository {
        val userFlow = MutableStateFlow<User?>(user)
        override val sessionState: Flow<SessionState> = flowOf(SessionState.Authenticated(user))
        override val currentUser: Flow<User?> = userFlow
        override val isAuthenticated: Boolean = true
        override val currentUserId: String = user.uid
        override suspend fun login(email: String, password: String): AppResult<User> = AppResult.Success(userFlow.value!!)
        override suspend fun loginWithGoogle(idToken: String): AppResult<User> = AppResult.Success(userFlow.value!!)
        override suspend fun register(name: String, email: String, password: String): AppResult<User> = AppResult.Success(userFlow.value!!)
        override suspend fun sendPasswordResetEmail(email: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun sendEmailVerification(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun continueAsGuest() {}
        override suspend fun logout() {}
    }

    @Test
    fun `ImageUploadValidator enforces JPG or PNG and 5MB limit`() {
        assertNull(ImageUploadValidator.validateAvatar("image/jpeg", 200_000L))
        assertNull(ImageUploadValidator.validateAvatar("image/png", 1_024_000L))

        assertEquals(ImageValidationError.EMPTY_IMAGE, ImageUploadValidator.validateAvatar("image/jpeg", 0L))
        assertEquals(ImageValidationError.UNSUPPORTED_TYPE, ImageUploadValidator.validateAvatar("image/gif", 100_000L))
        assertEquals(ImageValidationError.UNSUPPORTED_TYPE, ImageUploadValidator.validateAvatar("application/pdf", 100_000L))
        assertEquals(
            ImageValidationError.FILE_TOO_LARGE,
            ImageUploadValidator.validateAvatar("image/jpeg", ImageUploadValidator.MAX_AVATAR_RAW_BYTES + 1L)
        )
    }

    @Test
    fun `ProfileViewModel validates required name, saves profile, and handles avatar upload and removal`() = runTest {
        val initialUser = User(uid = "u1", name = "Insaf Ali", email = "insaf@example.com", points = 60, rank = RankLevel.CONTRIBUTOR)
        val userRepo = FakeUserRepository(initialUser)
        val authRepo = StubAuthRepo(initialUser)
        val vm = ProfileViewModel(authRepo, userRepo)

        vm.loadForEdit(initialUser)
        assertEquals("Insaf Ali", vm.editState.value.name)

        // Empty name blocked without calling repository
        vm.onEditNameChanged("   ")
        assertEquals(ValidationError.NAME_REQUIRED, vm.editState.value.nameError)
        vm.saveProfile("u1")
        assertEquals(0, userRepo.updateCalls)
        assertFalse(vm.editState.value.saveSucceeded)

        // Invalid chars blocked
        vm.onEditNameChanged("Insaf99")
        assertEquals(ValidationError.NAME_INVALID_CHARS, vm.editState.value.nameError)

        // Valid name saves cleanly
        vm.onEditNameChanged("Md. Insaf Ali")
        assertNull(vm.editState.value.nameError)
        vm.saveProfile("u1")
        assertEquals(1, userRepo.updateCalls)
        assertTrue(vm.editState.value.saveSucceeded)

        // Avatar upload & removal
        vm.uploadCompressedAvatar("u1", byteArrayOf(1, 2, 3), "image/jpeg")
        assertEquals("https://storage.example.com/avatars/u1/avatar.jpg", vm.editState.value.avatarUrl)

        vm.removeAvatar("u1")
        assertNull(vm.editState.value.avatarUrl)
    }

    @Test
    fun `ProfileViewModel contributions starts loading and does not re-subscribe when user metadata updates`() = runTest {
        val initialUser = User(uid = "u1", name = "Insaf Ali", points = 10, locationsAdded = 1)
        val contribution = RestroomLocation(id = "loc_1", name = "Gulshan Park Restroom", submittedBy = "u1")
        val contributionsFlow = MutableStateFlow(listOf(contribution))
        val userRepo = FakeUserRepository(initialUser, contributionsFlow)
        val authRepo = StubAuthRepo(initialUser)
        val vm = ProfileViewModel(authRepo, userRepo)

        // Before first collection, initialValue is null (loading) so empty text never flashes
        assertNull(vm.contributions.value)

        vm.contributions.test {
            val loaded = expectMostRecentItem()
            assertEquals(listOf(contribution), loaded)
            assertEquals(1, userRepo.contributionSubscribeCalls)

            // Updating points / locationsAdded for the same uid must NOT tear down & recreate the listener
            authRepo.userFlow.value = initialUser.copy(points = 35, locationsAdded = 2)
            assertEquals(1, userRepo.contributionSubscribeCalls)

            // Explicit pull-to-refresh re-subscribes cleanly without breaking state
            vm.refreshContributions()
            assertEquals(2, userRepo.contributionSubscribeCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `RankingEngine motivator helpers compute points to unlock reviewer and next rank`() {
        assertEquals(60, com.restroomfinder.app.util.RankingEngine.pointsToUnlockReviewer(140))
        assertEquals(0, com.restroomfinder.app.util.RankingEngine.pointsToUnlockReviewer(220))
        assertEquals(150, com.restroomfinder.app.util.RankingEngine.pointsToNextRank(RankLevel.TRUSTED, 350))
        assertEquals(0, com.restroomfinder.app.util.RankingEngine.pointsToNextRank(RankLevel.GUARDIAN, 600))
    }
}
