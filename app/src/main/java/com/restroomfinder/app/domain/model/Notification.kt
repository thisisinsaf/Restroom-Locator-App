package com.restroomfinder.app.domain.model

enum class NotificationCategory(val wireValue: String) {
    REVIEW_TASK("review_task"),
    PERSONAL("personal");

    companion object {
        fun fromWire(value: String?): NotificationCategory =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: PERSONAL
    }
}

enum class NotificationType(val wireValue: String) {
    PENDING_REVIEW("pending_review"),
    LOCATION_APPROVED("location_approved"),
    LOCATION_REJECTED("location_rejected"),
    RANK_UP("rank_up");

    companion object {
        fun fromWire(value: String?): NotificationType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: PENDING_REVIEW
    }
}

data class AppNotification(
    val id: String = "",
    val userId: String = "",
    val category: NotificationCategory = NotificationCategory.PERSONAL,
    val type: NotificationType = NotificationType.PENDING_REVIEW,
    val title: String = "",
    val body: String = "",
    val locationId: String? = null,
    val read: Boolean = false,
    val createdAt: Long = 0L
)
