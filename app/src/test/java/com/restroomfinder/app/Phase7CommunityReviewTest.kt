package com.restroomfinder.app

import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.domain.model.Vote
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.domain.repository.ReviewRepository
import com.restroomfinder.app.ui.review.ReviewViewModel
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.MapFilterEngine
import com.restroomfinder.app.util.VotingStateMachine
import com.restroomfinder.app.util.VotingStateMachine.VoteDenialReason
import com.restroomfinder.app.util.VotingStateMachine.VoteValidationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase7CommunityReviewTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val submitter = User(uid = "submitter_1", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
    private val normalUser = User(uid = "normal_1", role = UserRole.USER, rank = RankLevel.EXPLORER)
    private val reviewer1 = User(uid = "rev_1", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
    private val reviewer2 = User(uid = "rev_2", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
    private val reviewer3 = User(uid = "rev_3", role = UserRole.ADMIN, rank = RankLevel.GUARDIAN)

    private fun pendingLocation(
        approves: List<String> = emptyList(),
        rejects: List<String> = emptyList()
    ) = RestroomLocation(
        id = "loc_pending",
        name = "Banani New Restroom",
        region = "Banani",
        category = "Public",
        status = LocationStatus.PENDING,
        submittedBy = submitter.uid,
        approveVoters = approves,
        rejectVoters = rejects
    )

    @Test
    fun `Single reviewer cannot approve alone or vote twice, and 2 distinct approvals approve`() {
        val loc0 = pendingLocation()

        // 1st reviewer approves -> stays PENDING (1/2)
        val res1 = VotingStateMachine.evaluate(reviewer1, loc0, VoteDecision.APPROVE)
        assertTrue(res1 is VoteValidationResult.Allowed)
        val allowed1 = res1 as VoteValidationResult.Allowed
        assertEquals(LocationStatus.PENDING, allowed1.nextStatus)
        assertEquals(listOf("rev_1"), allowed1.nextApproveVoters)

        val locAfter1 = loc0.copy(approveVoters = allowed1.nextApproveVoters, status = allowed1.nextStatus)
        // Pending location is NEVER visible on the map
        assertTrue(MapFilterEngine.filterApproved(listOf(locAfter1), LocationFilter()).isEmpty())

        // Same reviewer tries to approve again -> DENIED
        val resDup = VotingStateMachine.evaluate(reviewer1, locAfter1, VoteDecision.APPROVE)
        assertEquals(VoteValidationResult.Denied(VoteDenialReason.ALREADY_VOTED), resDup)

        // 2nd distinct reviewer approves -> APPROVED (2/2)
        val res2 = VotingStateMachine.evaluate(reviewer2, locAfter1, VoteDecision.APPROVE)
        val allowed2 = res2 as VoteValidationResult.Allowed
        assertEquals(LocationStatus.APPROVED, allowed2.nextStatus)
        assertEquals(listOf("rev_1", "rev_2"), allowed2.nextApproveVoters)

        val locApproved = locAfter1.copy(approveVoters = allowed2.nextApproveVoters, status = allowed2.nextStatus)
        assertEquals(1, MapFilterEngine.filterApproved(listOf(locApproved), LocationFilter()).size)
    }

    @Test
    fun `Two distinct rejections reject location and keep it permanently off the map`() {
        val loc0 = pendingLocation()

        // Reject without reason or explanation -> DENIED
        assertEquals(
            VoteValidationResult.Denied(VoteDenialReason.REJECT_REASON_REQUIRED),
            VotingStateMachine.evaluate(reviewer1, loc0, VoteDecision.REJECT, reason = null, explanation = "Valid text")
        )
        assertEquals(
            VoteValidationResult.Denied(VoteDenialReason.REJECT_EXPLANATION_REQUIRED),
            VotingStateMachine.evaluate(reviewer1, loc0, VoteDecision.REJECT, reason = RejectReason.DUPLICATE, explanation = "no")
        )

        val res1 = VotingStateMachine.evaluate(
            reviewer1,
            loc0,
            VoteDecision.REJECT,
            RejectReason.DUPLICATE,
            "Already mapped 30m away"
        ) as VoteValidationResult.Allowed
        assertEquals(LocationStatus.PENDING, res1.nextStatus)

        val locAfter1 = loc0.copy(rejectVoters = res1.nextRejectVoters)
        val res2 = VotingStateMachine.evaluate(
            reviewer2,
            locAfter1,
            VoteDecision.REJECT,
            RejectReason.DUPLICATE,
            "Confirmed duplicate entry"
        ) as VoteValidationResult.Allowed
        assertEquals(LocationStatus.REJECTED, res2.nextStatus)

        val locRejected = locAfter1.copy(rejectVoters = res2.nextRejectVoters, status = res2.nextStatus)
        assertTrue(MapFilterEngine.filterApproved(listOf(locRejected), LocationFilter()).isEmpty())
    }

    @Test
    fun `Conflict rule — 1 approve and 1 reject stays pending until 3rd distinct reviewer breaks tie`() {
        val locAfterApprove = pendingLocation(approves = listOf("rev_1"))

        val resReject = VotingStateMachine.evaluate(
            reviewer2,
            locAfterApprove,
            VoteDecision.REJECT,
            RejectReason.WRONG_LOCATION,
            "Pin is in the middle of the lake"
        ) as VoteValidationResult.Allowed

        assertEquals(LocationStatus.PENDING, resReject.nextStatus)
        assertEquals(1, resReject.nextApproveVoters.size)
        assertEquals(1, resReject.nextRejectVoters.size)

        val tiedLoc = locAfterApprove.copy(rejectVoters = resReject.nextRejectVoters)
        val tieBreaker = VotingStateMachine.evaluate(reviewer3, tiedLoc, VoteDecision.APPROVE) as VoteValidationResult.Allowed
        assertEquals(LocationStatus.APPROVED, tieBreaker.nextStatus)
    }

    @Test
    fun `Submitter cannot vote on own location and non-reviewers are denied`() {
        val loc = pendingLocation()
        assertEquals(
            VoteValidationResult.Denied(VoteDenialReason.CANNOT_REVIEW_OWN_SUBMISSION),
            VotingStateMachine.evaluate(submitter, loc, VoteDecision.APPROVE)
        )
        assertEquals(
            VoteValidationResult.Denied(VoteDenialReason.NOT_A_REVIEWER),
            VotingStateMachine.evaluate(normalUser, loc, VoteDecision.APPROVE)
        )
    }

    @Test
    fun `Double-tapping Approve sends only ONE vote request`() = runTest {
        val gate = CompletableDeferred<AppResult<Unit>>()
        var submitCalls = 0

        val fakeReviewRepo = object : ReviewRepository {
            override fun observePendingQueue(): Flow<List<RestroomLocation>> = flowOf(emptyList())
            override fun observeVotesForLocation(locationId: String): Flow<List<Vote>> = flowOf(emptyList())
            override suspend fun hasReviewerVoted(locationId: String, reviewerUid: String): Boolean = false
            override suspend fun submitVote(
                locationId: String,
                decision: VoteDecision,
                reason: RejectReason?,
                explanation: String
            ): AppResult<Unit> {
                submitCalls++
                return gate.await()
            }
        }

        val fakeLocRepo = object : LocationRepository {
            override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = flowOf(emptyList())
            override fun observeLocationById(locationId: String): Flow<RestroomLocation?> = flowOf(null)
            override fun observeLocationRatings(locationId: String): Flow<List<Rating>> = flowOf(emptyList())
            override suspend fun getUserRating(locationId: String, uid: String): Rating? = null
            override suspend fun submitLocation(location: RestroomLocation, compressedPhotos: List<ByteArray>): AppResult<String> = AppResult.Success("id")
            override suspend fun findPotentialDuplicates(name: String, lat: Double, lng: Double): List<RestroomLocation> = emptyList()
            override suspend fun submitOrUpdateRating(locationId: String, uid: String, stars: Int, comment: String): AppResult<Unit> = AppResult.Success(Unit)
            override suspend fun submitReport(locationId: String, uid: String, issueType: ReportIssueType, description: String): AppResult<Unit> = AppResult.Success(Unit)
            override suspend fun getWalkingRoute(originLat: Double, originLng: Double, destLat: Double, destLng: Double): AppResult<WalkingRoute> = AppResult.Error("unused")
        }

        val vm = ReviewViewModel(fakeReviewRepo, fakeLocRepo)
        val loc = pendingLocation()

        // Rapid double-tap before first vote completes
        vm.approveLocation(reviewer1, loc)
        vm.approveLocation(reviewer1, loc)

        gate.complete(AppResult.Success(Unit))
        advanceUntilIdle()

        assertEquals(1, submitCalls)
    }
}
