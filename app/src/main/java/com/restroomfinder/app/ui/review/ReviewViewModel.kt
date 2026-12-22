package com.restroomfinder.app.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.Vote
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.domain.repository.ReviewRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.VotingStateMachine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReviewQueueFilter {
    ALL,
    NEEDS_MY_VOTE,
    DUPLICATES
}

data class ReviewQueueUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val allPending: List<RestroomLocation> = emptyList(),
    val filteredPending: List<RestroomLocation> = emptyList(),
    val selectedFilter: ReviewQueueFilter = ReviewQueueFilter.ALL
)

data class ReviewDetailUiState(
    val location: RestroomLocation? = null,
    val votes: List<Vote> = emptyList(),
    val isLoading: Boolean = true,
    val isSubmittingVote: Boolean = false,
    val hasVotedLocal: Boolean = false,
    val showRejectSheet: Boolean = false,
    val selectedRejectReason: RejectReason? = null,
    val rejectExplanation: String = "",
    val rejectReasonError: Boolean = false,
    val rejectExplanationError: Boolean = false,
    val errorMessage: String? = null,
    val voteSubmittedSuccess: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val reviewRepository: ReviewRepository,
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val queueFilter = MutableStateFlow(ReviewQueueFilter.ALL)
    private val currentReviewerUid = MutableStateFlow("")
    private val refreshTick = MutableStateFlow(0)
    private val _isRefreshing = MutableStateFlow(false)

    val queueState: StateFlow<ReviewQueueUiState> =
        combine(
            refreshTick.flatMapLatest { reviewRepository.observePendingQueue() },
            queueFilter,
            currentReviewerUid,
            _isRefreshing
        ) { pending, filter, uid, refreshing ->
            val filtered = when (filter) {
                ReviewQueueFilter.ALL -> pending
                ReviewQueueFilter.NEEDS_MY_VOTE -> pending.filter { loc ->
                    loc.submittedBy != uid && !VotingStateMachine.hasUserVoted(loc, uid)
                }
                ReviewQueueFilter.DUPLICATES -> pending.filter { it.possibleDuplicateOf != null }
            }
            ReviewQueueUiState(
                isLoading = false,
                isRefreshing = refreshing,
                allPending = pending,
                filteredPending = filtered,
                selectedFilter = filter
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewQueueUiState(isLoading = true)
        )

    fun refreshQueue() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshTick.update { it + 1 }
            delay(450L)
            _isRefreshing.value = false
        }
    }

    private val activeLocationId = MutableStateFlow<String?>(null)
    private val _detailFormState = MutableStateFlow(ReviewDetailUiState())

    val detailState: StateFlow<ReviewDetailUiState> =
        combine(
            activeLocationId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(null) else locationRepository.observeLocationById(id)
            },
            activeLocationId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(emptyList()) else reviewRepository.observeVotesForLocation(id)
            },
            _detailFormState
        ) { location, votes, form ->
            form.copy(
                location = location,
                votes = votes,
                isLoading = location == null && !activeLocationId.value.isNullOrBlank()
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewDetailUiState(isLoading = true)
        )

    fun setCurrentReviewerUid(uid: String) {
        currentReviewerUid.value = uid
    }

    fun selectQueueFilter(filter: ReviewQueueFilter) {
        queueFilter.value = filter
    }

    fun loadReviewDetail(locationId: String, reviewerUid: String) {
        currentReviewerUid.value = reviewerUid
        if (activeLocationId.value != locationId) {
            activeLocationId.value = locationId
            _detailFormState.value = ReviewDetailUiState(isLoading = true)
            viewModelScope.launch {
                val alreadyVoted = reviewRepository.hasReviewerVoted(locationId, reviewerUid)
                _detailFormState.update { it.copy(hasVotedLocal = alreadyVoted) }
            }
        }
    }

    fun approveLocation(voter: User, location: RestroomLocation) {
        // Synchronous double-tap guard
        if (_detailFormState.value.isSubmittingVote) return

        when (val check = VotingStateMachine.evaluate(voter, location, VoteDecision.APPROVE)) {
            is VotingStateMachine.VoteValidationResult.Denied -> {
                _detailFormState.update { it.copy(errorMessage = denialMessage(check.reason)) }
                return
            }
            is VotingStateMachine.VoteValidationResult.Allowed -> Unit
        }

        _detailFormState.update { it.copy(isSubmittingVote = true, errorMessage = null) }
        viewModelScope.launch {
            when (
                val result = reviewRepository.submitVote(
                    locationId = location.id,
                    decision = VoteDecision.APPROVE
                )
            ) {
                is AppResult.Success -> {
                    _detailFormState.update {
                        it.copy(
                            isSubmittingVote = false,
                            hasVotedLocal = true,
                            voteSubmittedSuccess = true
                        )
                    }
                }
                is AppResult.Error -> {
                    _detailFormState.update {
                        it.copy(isSubmittingVote = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun openRejectSheet() {
        _detailFormState.update {
            it.copy(
                showRejectSheet = true,
                rejectReasonError = false,
                rejectExplanationError = false,
                errorMessage = null
            )
        }
    }

    fun dismissRejectSheet() {
        _detailFormState.update { it.copy(showRejectSheet = false) }
    }

    fun onRejectReasonSelected(reason: RejectReason) {
        _detailFormState.update {
            it.copy(selectedRejectReason = reason, rejectReasonError = false, errorMessage = null)
        }
    }

    fun onRejectExplanationChanged(explanation: String) {
        _detailFormState.update {
            it.copy(rejectExplanation = explanation, rejectExplanationError = false, errorMessage = null)
        }
    }

    fun confirmRejectLocation(voter: User, location: RestroomLocation) {
        // Synchronous double-tap guard
        if (_detailFormState.value.isSubmittingVote) return

        val form = _detailFormState.value
        val reason = form.selectedRejectReason
        val explanation = form.rejectExplanation.trim()

        val reasonMissing = reason == null
        val explanationShort = explanation.length < VotingStateMachine.MIN_EXPLANATION_LENGTH
        if (reasonMissing || explanationShort) {
            _detailFormState.update {
                it.copy(
                    rejectReasonError = reasonMissing,
                    rejectExplanationError = explanationShort
                )
            }
            return
        }

        when (
            val check = VotingStateMachine.evaluate(
                voter = voter,
                location = location,
                decision = VoteDecision.REJECT,
                reason = reason,
                explanation = explanation
            )
        ) {
            is VotingStateMachine.VoteValidationResult.Denied -> {
                _detailFormState.update {
                    it.copy(showRejectSheet = false, errorMessage = denialMessage(check.reason))
                }
                return
            }
            is VotingStateMachine.VoteValidationResult.Allowed -> Unit
        }

        _detailFormState.update { it.copy(isSubmittingVote = true, errorMessage = null) }
        viewModelScope.launch {
            when (
                val result = reviewRepository.submitVote(
                    locationId = location.id,
                    decision = VoteDecision.REJECT,
                    reason = reason,
                    explanation = explanation
                )
            ) {
                is AppResult.Success -> {
                    _detailFormState.update {
                        it.copy(
                            isSubmittingVote = false,
                            showRejectSheet = false,
                            hasVotedLocal = true,
                            voteSubmittedSuccess = true
                        )
                    }
                }
                is AppResult.Error -> {
                    _detailFormState.update {
                        it.copy(
                            isSubmittingVote = false,
                            showRejectSheet = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun consumeVoteSubmitted() {
        _detailFormState.update { it.copy(voteSubmittedSuccess = false) }
    }

    private fun denialMessage(reason: VotingStateMachine.VoteDenialReason): String = when (reason) {
        VotingStateMachine.VoteDenialReason.NOT_A_REVIEWER ->
            "Only community reviewers can vote on pending locations"
        VotingStateMachine.VoteDenialReason.NOT_PENDING ->
            "This location is no longer pending review"
        VotingStateMachine.VoteDenialReason.CANNOT_REVIEW_OWN_SUBMISSION ->
            "You cannot review your own location"
        VotingStateMachine.VoteDenialReason.ALREADY_VOTED ->
            "You have already reviewed this location"
        VotingStateMachine.VoteDenialReason.REJECT_REASON_REQUIRED ->
            "Please select a reason"
        VotingStateMachine.VoteDenialReason.REJECT_EXPLANATION_REQUIRED ->
            "Please provide an explanation"
    }
}
