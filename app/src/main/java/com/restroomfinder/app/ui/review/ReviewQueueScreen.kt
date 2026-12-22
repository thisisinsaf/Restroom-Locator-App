package com.restroomfinder.app.ui.review

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.ui.components.CategoryFlatBadge
import com.restroomfinder.app.ui.components.RestroomEmptyView
import com.restroomfinder.app.ui.components.SkeletonCardList
import com.restroomfinder.app.ui.components.SlidingPillTabBar
import com.restroomfinder.app.ui.theme.AppTheme
import com.restroomfinder.app.util.VotingStateMachine
import java.text.DateFormat
import java.util.Date

/**
 * 14_Review_Queue: Reviewer-only queue of pending restroom submissions with filter chips,
 * vote count badges (n/2), duplicate tags, and already-reviewed indicator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewQueueScreen(
    state: ReviewQueueUiState,
    currentUserUid: String,
    onFilterSelected: (ReviewQueueFilter) -> Unit,
    onLocationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.review_queue_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Sliding Pill Tab Bar for Review Queue filters
            val filterOptions = listOf(
                ReviewQueueFilter.ALL to stringResource(R.string.review_filter_all, state.allPending.size),
                ReviewQueueFilter.NEEDS_MY_VOTE to stringResource(R.string.review_filter_needs_vote),
                ReviewQueueFilter.DUPLICATES to stringResource(R.string.review_filter_duplicates)
            )
            val selectedTabIndex = filterOptions.indexOfFirst { it.first == state.selectedFilter }
                .coerceAtLeast(0)

            SlidingPillTabBar(
                items = filterOptions.map { it.second },
                selectedIndex = selectedTabIndex,
                onSelect = { idx -> onFilterSelected(filterOptions[idx].first) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                Crossfade(
                    targetState = state.isLoading,
                    animationSpec = tween(durationMillis = 220),
                    label = "review_queue_skeleton_handoff",
                    modifier = Modifier.fillMaxSize()
                ) { loading ->
                    when {
                        loading -> SkeletonCardList(count = 4)
                        state.filteredPending.isEmpty() -> RestroomEmptyView(
                            message = stringResource(R.string.review_queue_empty),
                            icon = Icons.AutoMirrored.Outlined.FactCheck,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.filteredPending, key = { it.id }) { loc ->
                                    val alreadyVoted = VotingStateMachine.hasUserVoted(loc, currentUserUid)
                                    PendingReviewCard(
                                        location = loc,
                                        alreadyVoted = alreadyVoted,
                                        isOwnSubmission = loc.submittedBy == currentUserUid,
                                        onClick = { onLocationClick(loc.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingReviewCard(
    location: RestroomLocation,
    alreadyVoted: Boolean,
    isOwnSubmission: Boolean,
    onClick: () -> Unit
) {
    val extended = AppTheme.extendedColors
    val dateStr = if (location.createdAt > 0L) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(location.createdAt))
    } else {
        ""
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (alreadyVoted) 0.7f else 1f)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryFlatBadge(
                    category = location.category,
                    size = 36.dp,
                    iconSize = 18.dp
                )
                Text(
                    text = location.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    color = extended.warningContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = stringResource(
                            R.string.review_vote_progress_badge,
                            location.approveVoters.size,
                            VotingStateMachine.REQUIRED_VOTES_THRESHOLD
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.onWarningContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = listOf(location.category, location.region).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val submitterText = listOf(
                location.submitterName.ifBlank { stringResource(R.string.review_anonymous_submitter) },
                dateStr
            ).filter { it.isNotBlank() }.joinToString(" • ")

            Text(
                text = stringResource(R.string.review_submitted_by_format, submitterText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (location.possibleDuplicateOf != null) {
                Text(
                    text = stringResource(R.string.review_possible_duplicate_tag),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (alreadyVoted) {
                Text(
                    text = stringResource(R.string.review_already_reviewed_short),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (isOwnSubmission) {
                Text(
                    text = stringResource(R.string.review_own_submission_short),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
