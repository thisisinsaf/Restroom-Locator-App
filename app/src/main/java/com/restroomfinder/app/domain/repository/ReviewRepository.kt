package com.restroomfinder.app.domain.repository

import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.Vote
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.flow.Flow

interface ReviewRepository {
    fun observePendingQueue(): Flow<List<RestroomLocation>>
    fun observeVotesForLocation(locationId: String): Flow<List<Vote>>
    suspend fun hasReviewerVoted(locationId: String, reviewerUid: String): Boolean

    /**
     * Executes server-side via Cloud Function / transaction (`submitVote`).
     * Requires 2 distinct reviewers to approve or reject; mandatory reason & explanation on reject.
     */
    suspend fun submitVote(
        locationId: String,
        decision: VoteDecision,
        reason: RejectReason? = null,
        explanation: String = ""
    ): AppResult<Unit>
}
