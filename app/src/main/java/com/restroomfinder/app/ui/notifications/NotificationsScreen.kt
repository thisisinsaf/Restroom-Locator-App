package com.restroomfinder.app.ui.notifications

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R
import com.restroomfinder.app.domain.model.AppNotification
import com.restroomfinder.app.domain.model.NotificationType
import com.restroomfinder.app.ui.components.AppTextButton
import com.restroomfinder.app.ui.components.RestroomEmptyView
import com.restroomfinder.app.ui.components.SkeletonCardList
import com.restroomfinder.app.ui.components.SlidingPillTabBar
import com.restroomfinder.app.ui.theme.AppTheme
import java.text.DateFormat
import java.util.Date

/**
 * 17_Notifications & 18_Notification_Types:
 * Two-section alerts screen (Review tasks & Personal) with unread dots, type-specific icons,
 * Mark all as read action, and tap-to-read + navigate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    state: NotificationsUiState,
    onTabSelected: (AlertsTab) -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (AppNotification) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_alerts),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    if (state.hasAnyUnread) {
                        AppTextButton(
                            text = stringResource(R.string.alerts_mark_all_read),
                            onClick = onMarkAllRead
                        )
                    }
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
            if (state.isReviewer) {
                val tabs = listOf(
                    AlertsTab.REVIEW_TASKS to stringResource(
                        R.string.alerts_tab_review_tasks,
                        state.unreadReviewCount
                    ),
                    AlertsTab.PERSONAL to stringResource(
                        R.string.alerts_tab_personal,
                        state.unreadPersonalCount
                    )
                )
                val selectedIdx = tabs.indexOfFirst { it.first == state.selectedTab }.coerceAtLeast(0)
                SlidingPillTabBar(
                    items = tabs.map { it.second },
                    selectedIndex = selectedIdx,
                    onSelect = { idx -> onTabSelected(tabs[idx].first) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            val visibleItems = when (state.selectedTab) {
                AlertsTab.REVIEW_TASKS -> state.reviewTasks
                AlertsTab.PERSONAL -> state.personalNotifications
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                Crossfade(
                    targetState = state.isLoading,
                    animationSpec = tween(durationMillis = 220),
                    label = "alerts_skeleton_handoff",
                    modifier = Modifier.fillMaxSize()
                ) { loading ->
                    when {
                        loading -> SkeletonCardList(count = 5)
                        visibleItems.isEmpty() -> RestroomEmptyView(
                            message = stringResource(
                                if (state.selectedTab == AlertsTab.REVIEW_TASKS) {
                                    R.string.alerts_empty_review_tasks
                                } else {
                                    R.string.alerts_empty_personal
                                }
                            ),
                            icon = Icons.Outlined.NotificationsNone,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(visibleItems, key = { it.id }) { notif ->
                                    NotificationItemCard(
                                        notification = notif,
                                        onClick = { onNotificationClick(notif) }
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
private fun NotificationItemCard(
    notification: AppNotification,
    onClick: () -> Unit
) {
    val extended = AppTheme.extendedColors
    val (icon, bgColor, iconTint) = when (notification.type) {
        NotificationType.PENDING_REVIEW -> Triple(
            Icons.Outlined.RateReview,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        NotificationType.LOCATION_APPROVED -> Triple(
            Icons.Outlined.CheckCircle,
            extended.successContainer,
            extended.onSuccessContainer
        )
        NotificationType.LOCATION_REJECTED -> Triple(
            Icons.Outlined.Cancel,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        NotificationType.RANK_UP -> Triple(
            Icons.Outlined.Star,
            extended.warningContainer,
            extended.onWarningContainer
        )
    }

    val timeStr = if (notification.createdAt > 0L) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(notification.createdAt))
    } else {
        ""
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = bgColor,
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (!notification.read) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (!notification.read) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                Text(
                    text = notification.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (timeStr.isNotBlank()) {
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
