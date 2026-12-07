package com.restroomfinder.app

import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.ui.navigation.RouteGuard
import com.restroomfinder.app.ui.navigation.Routes
import com.restroomfinder.app.util.SafeErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.SocketTimeoutException
import javax.xml.parsers.DocumentBuilderFactory

class Phase11PolishSecurityTest {

    @Test
    fun safeErrorMapper_blocksBackendVendorLeakageAndMapsKnownCauses() {
        val firebaseLeak = RuntimeException("FirebaseFirestoreException: PERMISSION_DENIED on /locations/123")
        val sanitizedPerm = SafeErrorMapper.sanitize(firebaseLeak)
        assertEquals(SafeErrorMapper.PERMISSION_ERROR, sanitizedPerm)
        assertFalse(sanitizedPerm.lowercase().contains("firebase"))
        assertFalse(sanitizedPerm.lowercase().contains("firestore"))

        val rateLimit = RuntimeException("HttpsError: resource-exhausted")
        assertEquals(SafeErrorMapper.RATE_LIMIT_ERROR, SafeErrorMapper.sanitize(rateLimit))

        val timeout = RuntimeException("wrapped", SocketTimeoutException("read timed out"))
        assertEquals(SafeErrorMapper.NETWORK_ERROR, SafeErrorMapper.sanitize(timeout))

        val mapboxLeak = RuntimeException("Mapbox HTTP 401 unauthorized token")
        assertEquals(SafeErrorMapper.GENERIC_ERROR, SafeErrorMapper.sanitize(mapboxLeak))

        val safeCustom = RuntimeException("Please choose a valid region.")
        assertEquals("Please choose a valid region.", SafeErrorMapper.sanitize(safeCustom))
    }

    @Test
    fun routeGuard_blocksGuestsAndNormalUsersFromPrivilegedRoutes() {
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.ADD_LOCATION, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Guest))
        assertEquals(Routes.LOGIN, RouteGuard.resolveRedirect(Routes.PROFILE, SessionState.Guest))
        assertEquals(null, RouteGuard.resolveRedirect(Routes.MAP, SessionState.Guest))

        val normalUser = User(uid = "u1", name = "Normal User", role = UserRole.USER, rank = RankLevel.CONTRIBUTOR)
        assertEquals(
            Routes.MAP,
            RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(normalUser))
        )
        assertEquals(
            Routes.MAP,
            RouteGuard.resolveRedirect(Routes.REVIEW_DETAIL, SessionState.Authenticated(normalUser))
        )

        val reviewer = User(uid = "r1", name = "Trusted Reviewer", role = UserRole.REVIEWER, rank = RankLevel.TRUSTED)
        assertEquals(
            null,
            RouteGuard.resolveRedirect(Routes.REVIEW_QUEUE, SessionState.Authenticated(reviewer))
        )
    }

    @Test
    fun stringsXml_englishAndBanglaHaveExactKeyParity() {
        val enFile = resolveProjectFile("app/src/main/res/values/strings.xml")
        val bnFile = resolveProjectFile("app/src/main/res/values-bn/strings.xml")

        val enKeys = parseStringKeys(enFile)
        val bnKeys = parseStringKeys(bnFile)

        assertTrue("English strings should not be empty", enKeys.isNotEmpty())
        assertEquals("Missing Bangla translations", emptySet<String>(), enKeys - bnKeys)
        assertEquals("Extra Bangla translations", emptySet<String>(), bnKeys - enKeys)
    }

    @Test
    fun firestoreRules_enforceKeySecurityInvariants() {
        val rulesFile = resolveProjectFile("firebase/firestore.rules")
        val rules = rulesFile.readText()

        assertTrue(rules.contains("affectedKeys().hasOnly(['name', 'avatarUrl', 'fcmToken', 'updatedAt'])"))
        assertTrue(rules.contains("allow update, delete: if false;"))
        assertTrue(rules.contains("match /votes/{uid}"))
        assertTrue(rules.contains("match /point_transactions/{txId}"))
    }

    private fun resolveProjectFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val fromAppDir = File("..", relativePath)
        if (fromAppDir.exists()) return fromAppDir
        error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    private fun parseStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
            if (!name.isNullOrBlank()) keys += name
        }
        return keys
    }
}
