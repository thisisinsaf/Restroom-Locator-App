package com.restroomfinder.app.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.ui.auth.AuthErrorBanner
import com.restroomfinder.app.ui.components.FullScreenImageViewerDialog
import com.restroomfinder.app.ui.components.RestroomLoadingView
import com.restroomfinder.app.ui.components.StatusBadge
import com.restroomfinder.app.ui.theme.AppTheme
import com.restroomfinder.app.util.VotingStateMachine

/**
 * 15_Review_Detail: Full submission metadata, duplicate warning, vote progress (Approvals/Rejections),
 * past votes with rejection explanations, and Reject/Approve controls (disabled for own or already-voted).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewDetailScreen(
    state: ReviewDetailUiState,
    currentUser: User,
    onApproveClick: () -> Unit,
    onOpenRejectSheet: () -> Unit,
    onDismissRejectSheet: () -> Unit,
    onRejectReasonSelected: (com.restroomfinder.app.domain.model.RejectReason) -> Unit,
    onRejectExplanationChanged: (String) -> Unit,
    onConfirmReject: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val location = state.location
    val isOwnSubmission = location?.submittedBy == currentUser.uid
    val hasAlreadyVoted = state.hasVotedLocal ||
        (location != null && VotingStateMachine.hasUserVoted(location, currentUser.uid))

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.review_detail_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            if (location != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        when {
                            isOwnSubmission -> {
                                Text(
                                    text = stringResource(R.string.review_cannot_review_own),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            hasAlreadyVoted -> {
                                Text(
                                    text = stringResource(R.string.review_already_reviewed_banner),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenRejectSheet,
                                        enabled = !state.isSubmittingVote,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.review_reject_button),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    Button(
                                        onClick = onApproveClick,
                                        enabled = !state.isSubmittingVote,
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AppTheme.extendedColors.success,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(text = stringResource(R.string.review_approve_button))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        if (state.isLoading || location == null) {
            RestroomLoadingView(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.errorMessage.isNullOrBlank()) {
                AuthErrorBanner(message = state.errorMessage, modifier = Modifier.fillMaxWidth())
            }

            var fullScreenPhotoIndex by rememberSaveable(location.id) { mutableStateOf<Int?>(null) }

            if (location.photos.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(location.photos) { index, url ->
                        AsyncImage(
                            model = url,
                            contentDescription = location.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(220.dp)
                                .height(140.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { fullScreenPhotoIndex = index }
                        )
                    }
                }
            }

            val activePhotoIndex = fullScreenPhotoIndex
            if (activePhotoIndex != null && location.photos.isNotEmpty()) {
                FullScreenImageViewerDialog(
                    imageUrls = location.photos,
                    initialIndex = activePhotoIndex,
                    contentDescription = location.name,
                    onDismiss = { fullScreenPhotoIndex = null }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = location.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                StatusBadge(status = location.status)
            }

            Text(
                text = listOf(location.category, location.region, location.gender.name)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (location.possibleDuplicateOf != null) {
                val extended = AppTheme.extendedColors
                Surface(
                    color = extended.warningContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.review_duplicate_warning_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onWarningContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Submission details card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = String.format("Coordinates: %.5f° N, %.5f° E", location.lat, location.lng),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (location.address.isNotBlank()) {
                        Text(
                            text = "Address: ${location.address}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (location.accessibility.isNotEmpty()) {
                        Text(
                            text = "Accessibility: ${location.accessibility.joinToString { it.wireValue }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (location.features.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.detail_features_format, location.features.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (location.directionsNote.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.detail_directions_note_format, location.directionsNote),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Vote Progress & Past Votes History
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.review_vote_progress_summary,
                            location.approveVoters.size,
                            VotingStateMachine.REQUIRED_VOTES_THRESHOLD,
                            location.rejectVoters.size,
                            VotingStateMachine.REQUIRED_VOTES_THRESHOLD
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (state.votes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.review_no_votes_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.votes.forEach { vote ->
                            val toneColor = if (vote.decision == VoteDecision.APPROVE) {
                                AppTheme.extendedColors.success
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${vote.reviewerName.ifBlank { "Reviewer" }} — ${vote.decision.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = toneColor
                                )
                                if (vote.reason != null || vote.explanation.isNotBlank()) {
                                    val detail = listOfNotNull(
                                        vote.reason?.wireValue?.replace('_', ' '),
                                        vote.explanation.takeIf { it.isNotBlank() }
                                    ).joinToString(": ")
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (state.showRejectSheet) {
        RejectLocationSheet(
            selectedReason = state.selectedRejectReason,
            explanation = state.rejectExplanation,
            reasonError = state.rejectReasonError,
            explanationError = state.rejectExplanationError,
            isSubmitting = state.isSubmittingVote,
            onReasonSelected = onRejectReasonSelected,
            onExplanationChanged = onRejectExplanationChanged,
            onConfirmReject = onConfirmReject,
            onDismiss = onDismissRejectSheet
        )
    }
}
