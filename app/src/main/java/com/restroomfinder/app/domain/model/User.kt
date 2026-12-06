package com.restroomfinder.app.domain.model

enum class UserRole(val wireValue: String) {
    USER("user"),
    REVIEWER("reviewer"),
    ADMIN("admin");

    val isReviewerOrAdmin: Boolean
        get() = this == REVIEWER || this == ADMIN

    companion object {
        fun fromWire(value: String?): UserRole =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: USER
    }
}

enum class RankLevel(
    val title: String,
    val minPoints: Int,
    val canReview: Boolean
) {
    EXPLORER(title = "Explorer", minPoints = 0, canReview = false),
    CONTRIBUTOR(title = "Contributor", minPoints = 50, canReview = false),
    TRUSTED(title = "Trusted", minPoints = 200, canReview = true),
    GUARDIAN(title = "Guardian", minPoints = 500, canReview = true);

    fun nextRank(): RankLevel? = entries.getOrNull(ordinal + 1)

    fun progressToNext(points: Int): Float {
        val next = nextRank() ?: return 1f
        val span = (next.minPoints - minPoints).coerceAtLeast(1)
        val earnedInTier = (points - minPoints).coerceIn(0, span)
        return earnedInTier.toFloat() / span.toFloat()
    }

    companion object {
        fun fromPoints(points: Int): RankLevel =
            entries.lastOrNull { points >= it.minPoints } ?: EXPLORER
    }
}

data class User(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val avatarUrl: String? = null,
    val points: Int = 0,
    val rank: RankLevel = RankLevel.EXPLORER,
    val role: UserRole = UserRole.USER,
    val locationsAdded: Int = 0,
    val locationsApproved: Int = 0,
    val ratingsCount: Int = 0,
    val reportsCount: Int = 0,
    val fcmToken: String? = null,
    val emailVerified: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val canAccessReviewQueue: Boolean
        get() = role.isReviewerOrAdmin || rank.canReview

    val displayIdentifier: String
        get() = email.ifBlank { phone.orEmpty() }
}
