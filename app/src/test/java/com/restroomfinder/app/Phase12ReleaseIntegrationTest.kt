package com.restroomfinder.app

import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationFilter
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.util.GeoUtils
import com.restroomfinder.app.util.ImageUploadValidator
import com.restroomfinder.app.util.LocationValidator
import com.restroomfinder.app.util.MapFilterEngine
import com.restroomfinder.app.util.RankingEngine
import com.restroomfinder.app.util.VotingStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 12: Release-readiness regression & security test suite covering critical
 * end-to-end invariants across voting, security roles, image limits, duplicate detection,
 * ranking, and map visibility.
 */
class Phase12ReleaseIntegrationTest {

    @Test
    fun security_normalUserAndSubmitterCannotVoteOnPendingLocation() {
        val pendingLoc = RestroomLocation(
            id = "loc_sec_1",
            name = "Banani Plaza Restroom",
            region = "Banani",
            category = "Mall",
            submittedBy = "user_submitter",
            status = LocationStatus.PENDING
        )
        val normalUser = User(uid = "user_regular", role = UserRole.USER, rank = RankLevel.CONTRIBUTOR)
        val submitterAsReviewer = User(uid = "user_submitter", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)

        val normalResult = VotingStateMachine.evaluate(
            voter = normalUser,
            location = pendingLoc,
            decision = VoteDecision.APPROVE
        )
        assertEquals(
            VotingStateMachine.VoteValidationResult.Denied(VotingStateMachine.VoteDenialReason.NOT_A_REVIEWER),
            normalResult
        )

        val selfVoteResult = VotingStateMachine.evaluate(
            voter = submitterAsReviewer,
            location = pendingLoc,
            decision = VoteDecision.APPROVE
        )
        assertEquals(
            VotingStateMachine.VoteValidationResult.Denied(VotingStateMachine.VoteDenialReason.CANNOT_REVIEW_OWN_SUBMISSION),
            selfVoteResult
        )
    }

    @Test
    fun concurrentVoting_tieBreakAndDoubleVotePrevention() {
        val reviewerA = User(uid = "rev_a", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
        val reviewerB = User(uid = "rev_b", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
        val reviewerC = User(uid = "rev_c", role = UserRole.REVIEWER, rank = RankLevel.GUARDIAN)

        var loc = RestroomLocation(
            id = "loc_tie_1",
            name = "Dhanmondi Park Restroom",
            region = "Dhanmondi",
            category = "Park",
            submittedBy = "user_1",
            status = LocationStatus.PENDING
        )

        // Vote 1: Reviewer A approves -> still pending
        val v1 = VotingStateMachine.evaluate(reviewerA, loc, VoteDecision.APPROVE)
        assertTrue(v1 is VotingStateMachine.VoteValidationResult.Allowed)
        v1 as VotingStateMachine.VoteValidationResult.Allowed
        assertEquals(LocationStatus.PENDING, v1.nextStatus)
        loc = loc.copy(approveVoters = v1.nextApproveVoters, rejectVoters = v1.nextRejectVoters, status = v1.nextStatus)

        // Duplicate vote by Reviewer A -> blocked
        val dup = VotingStateMachine.evaluate(reviewerA, loc, VoteDecision.APPROVE)
        assertEquals(
            VotingStateMachine.VoteValidationResult.Denied(VotingStateMachine.VoteDenialReason.ALREADY_VOTED),
            dup
        )

        // Vote 2: Reviewer B rejects with valid reason -> 1 approve + 1 reject remains pending
        val v2 = VotingStateMachine.evaluate(
            voter = reviewerB,
            location = loc,
            decision = VoteDecision.REJECT,
            reason = RejectReason.DUPLICATE,
            explanation = "Duplicate of existing park restroom"
        )
        assertTrue(v2 is VotingStateMachine.VoteValidationResult.Allowed)
        v2 as VotingStateMachine.VoteValidationResult.Allowed
        assertEquals(LocationStatus.PENDING, v2.nextStatus)
        loc = loc.copy(approveVoters = v2.nextApproveVoters, rejectVoters = v2.nextRejectVoters, status = v2.nextStatus)

        // Pending location must NEVER appear on public map
        assertTrue(MapFilterEngine.filterApproved(listOf(loc), LocationFilter()).isEmpty())

        // Vote 3: Reviewer C approves -> 2 distinct approvals -> APPROVED
        val v3 = VotingStateMachine.evaluate(reviewerC, loc, VoteDecision.APPROVE)
        assertTrue(v3 is VotingStateMachine.VoteValidationResult.Allowed)
        v3 as VotingStateMachine.VoteValidationResult.Allowed
        assertEquals(LocationStatus.APPROVED, v3.nextStatus)
        loc = loc.copy(approveVoters = v3.nextApproveVoters, rejectVoters = v3.nextRejectVoters, status = v3.nextStatus)

        // Now visible on public map
        assertEquals(1, MapFilterEngine.filterApproved(listOf(loc), LocationFilter()).size)
    }

    @Test
    fun imageUploadLimits_enforceMimeTypeAndFiveMegabyteCap() {
        val fiveMb = ImageUploadValidator.MAX_AVATAR_RAW_BYTES
        assertNull(ImageUploadValidator.validateAvatar("image/jpeg", 1024L * 500L))
        assertNull(ImageUploadValidator.validateAvatar("image/png", fiveMb))
        assertEquals(
            ImageUploadValidator.ImageValidationError.FILE_TOO_LARGE,
            ImageUploadValidator.validateAvatar("image/jpeg", fiveMb + 1)
        )
        assertEquals(
            ImageUploadValidator.ImageValidationError.UNSUPPORTED_TYPE,
            ImageUploadValidator.validateAvatar("image/gif", 1024L)
        )
        assertEquals(
            ImageUploadValidator.ImageValidationError.UNSUPPORTED_TYPE,
            ImageUploadValidator.validateAvatar("application/pdf", 1024L)
        )
    }

    @Test
    fun addLocationValidation_andDuplicateRadiusCheck() {
        assertFalse(LocationValidator.isFormValid(name = "A", region = "", category = ""))
        assertNotNull(LocationValidator.validateName("A"))
        assertNotNull(LocationValidator.validateRegion(""))
        assertNotNull(LocationValidator.validateCategory(""))

        assertTrue(
            LocationValidator.isFormValid(
                name = "Gulshan South Park Restroom",
                region = "Gulshan",
                category = "Park"
            )
        )
        assertNull(LocationValidator.validateCoordinates(23.7925, 90.4078))

        // Within ~50m triggers duplicate proximity threshold
        val distMeters = GeoUtils.distanceMeters(23.7925, 90.4078, 23.7927, 90.4079)
        assertTrue("Expected < 50m proximity, got $distMeters", distMeters < 50.0)
    }

    @Test
    fun rankingAndDailyCaps_behaveConsistentlyForRelease() {
        assertEquals(RankLevel.EXPLORER, RankLevel.fromPoints(0))
        assertEquals(RankLevel.CONTRIBUTOR, RankLevel.fromPoints(50))
        assertEquals(RankLevel.TRUSTED, RankLevel.fromPoints(200))
        assertEquals(RankLevel.GUARDIAN, RankLevel.fromPoints(500))

        // Daily cap check
        assertEquals(2, RankingEngine.computeCappedAward(basePoints = 2, pointsEarnedToday = 8, dailyCap = 10))
        assertEquals(0, RankingEngine.computeCappedAward(basePoints = 2, pointsEarnedToday = 10, dailyCap = 10))
    }

    @Test
    fun mapFilterEngine_neverExposesPendingOrRejectedLocationsUnderAnyFilter() {
        val mixed = listOf(
            RestroomLocation(
                id = "p1",
                name = "Pending Mall",
                region = "Gulshan",
                category = "Mall",
                gender = GenderType.FEMALE,
                accessibility = setOf(AccessibilityFeature.WHEELCHAIR_ACCESS),
                avgRating = 5.0,
                status = LocationStatus.PENDING
            ),
            RestroomLocation(
                id = "r1",
                name = "Rejected Mall",
                region = "Gulshan",
                category = "Mall",
                gender = GenderType.FEMALE,
                accessibility = setOf(AccessibilityFeature.WHEELCHAIR_ACCESS),
                avgRating = 5.0,
                status = LocationStatus.REJECTED
            )
        )
        val filtered = MapFilterEngine.filterApproved(
            mixed,
            LocationFilter(femaleFriendlyOnly = true, accessibleOnly = true, minRating = 4)
        )
        assertTrue("Non-approved locations must never appear on map", filtered.isEmpty())
    }
}
