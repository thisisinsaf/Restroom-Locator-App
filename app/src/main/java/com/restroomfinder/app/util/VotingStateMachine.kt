package com.restroomfinder.app.util

import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.VoteDecision

/**
 * Pure Kotlin state machine mirroring the server-side `submitVote` Cloud Function rules.
 * Used for immediate client-side UI guards and deterministic JVM unit testing.
 */
object VotingStateMachine {

    const val REQUIRED_VOTES_THRESHOLD = 2
    const val MIN_EXPLANATION_LENGTH = 5

    sealed interface VoteValidationResult {
        data class Allowed(
            val nextApproveVoters: List<String>,
            val nextRejectVoters: List<String>,
            val nextStatus: LocationStatus
        ) : VoteValidationResult

        data class Denied(val reason: VoteDenialReason) : VoteValidationResult
    }

    enum class VoteDenialReason {
        NOT_A_REVIEWER,
        NOT_PENDING,
        CANNOT_REVIEW_OWN_SUBMISSION,
        ALREADY_VOTED,
        REJECT_REASON_REQUIRED,
        REJECT_EXPLANATION_REQUIRED
    }

    fun hasUserVoted(location: RestroomLocation, reviewerUid: String): Boolean {
        return reviewerUid in location.approveVoters || reviewerUid in location.rejectVoters
    }

    fun evaluate(
        voter: User,
        location: RestroomLocation,
        decision: VoteDecision,
        reason: RejectReason? = null,
        explanation: String = ""
    ): VoteValidationResult {
        if (!voter.canAccessReviewQueue) {
            return VoteValidationResult.Denied(VoteDenialReason.NOT_A_REVIEWER)
        }
        if (location.status != LocationStatus.PENDING) {
            return VoteValidationResult.Denied(VoteDenialReason.NOT_PENDING)
        }
        if (location.submittedBy == voter.uid) {
            return VoteValidationResult.Denied(VoteDenialReason.CANNOT_REVIEW_OWN_SUBMISSION)
        }
        if (hasUserVoted(location, voter.uid)) {
            return VoteValidationResult.Denied(VoteDenialReason.ALREADY_VOTED)
        }
        if (decision == VoteDecision.REJECT) {
            if (reason == null) {
                return VoteValidationResult.Denied(VoteDenialReason.REJECT_REASON_REQUIRED)
            }
            if (explanation.trim().length < MIN_EXPLANATION_LENGTH) {
                return VoteValidationResult.Denied(VoteDenialReason.REJECT_EXPLANATION_REQUIRED)
            }
        }

        val nextApproves = if (decision == VoteDecision.APPROVE) {
            (location.approveVoters + voter.uid).distinct()
        } else {
            location.approveVoters.distinct()
        }
        val nextRejects = if (decision == VoteDecision.REJECT) {
            (location.rejectVoters + voter.uid).distinct()
        } else {
            location.rejectVoters.distinct()
        }

        val nextStatus = when {
            nextApproves.size >= REQUIRED_VOTES_THRESHOLD -> LocationStatus.APPROVED
            nextRejects.size >= REQUIRED_VOTES_THRESHOLD -> LocationStatus.REJECTED
            else -> LocationStatus.PENDING
        }

        return VoteValidationResult.Allowed(
            nextApproveVoters = nextApproves,
            nextRejectVoters = nextRejects,
            nextStatus = nextStatus
        )
    }
}
