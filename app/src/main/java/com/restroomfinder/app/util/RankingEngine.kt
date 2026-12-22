package com.restroomfinder.app.util

import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole

data class RankingConfig(
    val pointsLocationApproved: Int = 25,
    val pointsRating: Int = 5,
    val pointsReport: Int = 5,
    val dailyRatingPointsCap: Int = 25,
    val dailyReportPointsCap: Int = 15,
    val reviewerMinPoints: Int = RankLevel.TRUSTED.minPoints,
    val reviewerMinAccountAgeDays: Int = 7
)

data class RankUpdateResult(
    val updatedUser: User,
    val awardedPoints: Int,
    val rankedUp: Boolean,
    val promotedToReviewer: Boolean
)

/**
 * Pure Kotlin mirror of the server-side `rankingEngine.ts` Cloud Function rules.
 */
object RankingEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun computeCappedAward(
        basePoints: Int,
        pointsEarnedToday: Int,
        dailyCap: Int
    ): Int {
        if (basePoints <= 0) return 0
        if (dailyCap <= 0) return basePoints
        val remaining = (dailyCap - pointsEarnedToday).coerceAtLeast(0)
        return minOf(basePoints, remaining)
    }

    fun isEligibleForReviewer(
        points: Int,
        createdAtMs: Long,
        nowMs: Long,
        config: RankingConfig = RankingConfig()
    ): Boolean {
        if (points < config.reviewerMinPoints) return false
        val minAgeMs = config.reviewerMinAccountAgeDays * DAY_MS
        return createdAtMs > 0L && (nowMs - createdAtMs) >= minAgeMs
    }

    fun pointsToUnlockReviewer(
        points: Int,
        config: RankingConfig = RankingConfig()
    ): Int = (config.reviewerMinPoints - points).coerceAtLeast(0)

    fun pointsToNextRank(rank: RankLevel, points: Int): Int {
        val next = rank.nextRank() ?: return 0
        return (next.minPoints - points).coerceAtLeast(0)
    }

    fun applyAward(
        user: User,
        basePoints: Int,
        pointsEarnedToday: Int = 0,
        dailyCap: Int = 0,
        nowMs: Long = System.currentTimeMillis(),
        config: RankingConfig = RankingConfig()
    ): RankUpdateResult {
        val awarded = computeCappedAward(basePoints, pointsEarnedToday, dailyCap)
        val nextPoints = (user.points + awarded).coerceAtLeast(0)
        val nextRank = RankLevel.fromPoints(nextPoints)
        val rankedUp = nextRank.ordinal > user.rank.ordinal

        val promotedToReviewer = user.role == UserRole.USER &&
            isEligibleForReviewer(nextPoints, user.createdAt, nowMs, config)
        val nextRole = if (promotedToReviewer) UserRole.REVIEWER else user.role

        return RankUpdateResult(
            updatedUser = user.copy(
                points = nextPoints,
                rank = nextRank,
                role = nextRole,
                updatedAt = nowMs
            ),
            awardedPoints = awarded,
            rankedUp = rankedUp,
            promotedToReviewer = promotedToReviewer
        )
    }
}
