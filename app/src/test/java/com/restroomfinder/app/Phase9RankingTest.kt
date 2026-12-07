package com.restroomfinder.app

import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.util.RankingConfig
import com.restroomfinder.app.util.RankingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase9RankingTest {

    private val dayMs = 24L * 60L * 60L * 1000L

    @Test
    fun `Approving a location raises points and upgrades rank automatically`() {
        val now = 20L * dayMs
        val user = User(
            uid = "u1",
            name = "Insaf",
            points = 30,
            rank = RankLevel.EXPLORER,
            role = UserRole.USER,
            createdAt = 1L * dayMs
        )

        val result = RankingEngine.applyAward(
            user = user,
            basePoints = RankingConfig().pointsLocationApproved,
            nowMs = now
        )

        assertEquals(25, result.awardedPoints)
        assertEquals(55, result.updatedUser.points)
        assertEquals(RankLevel.CONTRIBUTOR, result.updatedUser.rank)
        assertTrue(result.rankedUp)
        assertFalse(result.promotedToReviewer)
    }

    @Test
    fun `Daily caps prevent rating and report point farming`() {
        val cfg = RankingConfig()
        assertEquals(5, RankingEngine.computeCappedAward(cfg.pointsRating, pointsEarnedToday = 20, dailyCap = cfg.dailyRatingPointsCap))
        assertEquals(0, RankingEngine.computeCappedAward(cfg.pointsRating, pointsEarnedToday = 25, dailyCap = cfg.dailyRatingPointsCap))
        assertEquals(0, RankingEngine.computeCappedAward(cfg.pointsReport, pointsEarnedToday = 15, dailyCap = cfg.dailyReportPointsCap))
    }

    @Test
    fun `Reviewer role unlocks only when both minimum rank Trusted and 7-day account age are met`() {
        val now = 20L * dayMs

        // Brand-new account (2 days old) crosses 200 pts -> ranks up to TRUSTED, but role stays USER
        val newAccount = User(
            uid = "u_new",
            points = 180,
            rank = RankLevel.CONTRIBUTOR,
            role = UserRole.USER,
            createdAt = now - (2L * dayMs)
        )
        val resNew = RankingEngine.applyAward(newAccount, basePoints = 25, nowMs = now)
        assertEquals(RankLevel.TRUSTED, resNew.updatedUser.rank)
        assertEquals(UserRole.USER, resNew.updatedUser.role)
        assertFalse(resNew.promotedToReviewer)

        // Mature account (10 days old) crosses 200 pts -> promoted to REVIEWER!
        val matureAccount = newAccount.copy(uid = "u_mature", createdAt = now - (10L * dayMs))
        val resMature = RankingEngine.applyAward(matureAccount, basePoints = 25, nowMs = now)
        assertEquals(RankLevel.TRUSTED, resMature.updatedUser.rank)
        assertEquals(UserRole.REVIEWER, resMature.updatedUser.role)
        assertTrue(resMature.promotedToReviewer)
    }
}
