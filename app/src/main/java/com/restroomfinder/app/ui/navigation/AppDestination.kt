package com.restroomfinder.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.restroomfinder.app.R

object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"

    const val MAP = "map"
    const val ADD_LOCATION = "add_location"
    const val REVIEW_QUEUE = "review_queue"
    const val NOTIFICATIONS = "notifications"
    const val PROFILE = "profile"

    const val EDIT_PROFILE = "edit_profile"
    const val SETTINGS = "settings"
    const val RANK_INFO = "rank_info"
    const val REVIEW_DETAIL = "review_detail/{locationId}"
    const val REPORT_LOCATION = "report_location/{locationId}"
}

enum class BottomNavTab(
    val route: String,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val reviewerOnly: Boolean = false
) {
    MAP(
        route = Routes.MAP,
        labelRes = R.string.nav_map,
        selectedIcon = Icons.Filled.Map,
        unselectedIcon = Icons.Outlined.Map
    ),
    ADD(
        route = Routes.ADD_LOCATION,
        labelRes = R.string.nav_add,
        selectedIcon = Icons.Filled.AddLocationAlt,
        unselectedIcon = Icons.Outlined.AddLocationAlt
    ),
    REVIEW(
        route = Routes.REVIEW_QUEUE,
        labelRes = R.string.nav_review,
        selectedIcon = Icons.AutoMirrored.Filled.FactCheck,
        unselectedIcon = Icons.AutoMirrored.Outlined.FactCheck,
        reviewerOnly = true
    ),
    ALERTS(
        route = Routes.NOTIFICATIONS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = Icons.Outlined.Notifications
    ),
    PROFILE(
        route = Routes.PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person
    )
}
