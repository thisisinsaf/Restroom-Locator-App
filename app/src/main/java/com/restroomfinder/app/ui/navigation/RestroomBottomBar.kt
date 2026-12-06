package com.restroomfinder.app.ui.navigation

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.restroomfinder.app.R

@Composable
fun RestroomBottomBar(
    currentRoute: String?,
    onTabSelected: (BottomNavTab) -> Unit,
    showReviewTab: Boolean,
    unreadAlertsCount: Int,
    modifier: Modifier = Modifier
) {
    val visibleTabs = BottomNavTab.entries.filter { !it.reviewerOnly || showReviewTab }

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        visibleTabs.forEach { tab ->
            val selected = currentRoute == tab.route
            val label = stringResource(tab.labelRes)
            val unreadDesc = if (tab == BottomNavTab.ALERTS && unreadAlertsCount > 0) {
                stringResource(R.string.cd_unread_notifications, unreadAlertsCount)
            } else {
                label
            }

            NavigationBarItem(
                selected = selected,
                onClick = { onTabSelected(tab) },
                icon = {
                    if (tab == BottomNavTab.ALERTS && unreadAlertsCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ) {
                                    Text(
                                        text = if (unreadAlertsCount > 99) "99+" else unreadAlertsCount.toString()
                                    )
                                }
                            },
                            modifier = Modifier.semantics { contentDescription = unreadDesc }
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label
                            )
                        }
                    } else {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label
                        )
                    }
                },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            )
        }
    }
}
