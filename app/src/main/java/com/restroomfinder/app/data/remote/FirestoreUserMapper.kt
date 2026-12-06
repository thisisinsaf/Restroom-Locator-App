package com.restroomfinder.app.data.remote

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole

object FirestoreUserMapper {

    const val COLLECTION_USERS = "users"

    fun toFirestoreMap(user: User): Map<String, Any?> = mapOf(
        "uid" to user.uid,
        "name" to user.name,
        "email" to user.email,
        "phone" to user.phone,
        "avatarUrl" to user.avatarUrl,
        "points" to user.points,
        "rank" to user.rank.name,
        "role" to user.role.wireValue,
        "locationsAdded" to user.locationsAdded,
        "locationsApproved" to user.locationsApproved,
        "ratingsCount" to user.ratingsCount,
        "reportsCount" to user.reportsCount,
        "fcmToken" to user.fcmToken,
        "emailVerified" to user.emailVerified,
        "createdAt" to user.createdAt,
        "updatedAt" to user.updatedAt
    )

    fun fromDocument(doc: DocumentSnapshot, fallbackFirebaseUser: FirebaseUser? = null): User {
        val points = (doc.getLong("points") ?: 0L).toInt()
        val storedRank = doc.getString("rank")?.let { raw ->
            RankLevel.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: RankLevel.fromPoints(points)

        val phone = doc.getString("phone")
        val rawEmail = doc.getString("email") ?: fallbackFirebaseUser?.email.orEmpty()
        val displayEmail = if (rawEmail.endsWith("@phone.restroomfinder.app")) "" else rawEmail

        return User(
            uid = doc.id.ifBlank { fallbackFirebaseUser?.uid.orEmpty() },
            name = doc.getString("name") ?: fallbackFirebaseUser?.displayName.orEmpty(),
            email = displayEmail,
            phone = phone,
            avatarUrl = doc.getString("avatarUrl") ?: fallbackFirebaseUser?.photoUrl?.toString(),
            points = points,
            rank = storedRank,
            role = UserRole.fromWire(doc.getString("role")),
            locationsAdded = (doc.getLong("locationsAdded") ?: 0L).toInt(),
            locationsApproved = (doc.getLong("locationsApproved") ?: 0L).toInt(),
            ratingsCount = (doc.getLong("ratingsCount") ?: 0L).toInt(),
            reportsCount = (doc.getLong("reportsCount") ?: 0L).toInt(),
            fcmToken = doc.getString("fcmToken"),
            emailVerified = fallbackFirebaseUser?.isEmailVerified ?: (doc.getBoolean("emailVerified") ?: false),
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }

    fun fallbackFromFirebaseUser(firebaseUser: FirebaseUser): User {
        val rawEmail = firebaseUser.email.orEmpty()
        val isSyntheticPhone = rawEmail.endsWith("@phone.restroomfinder.app")
        val extractedPhone = if (isSyntheticPhone) "+${rawEmail.substringBefore('@')}" else null
        return User(
            uid = firebaseUser.uid,
            name = firebaseUser.displayName.orEmpty(),
            email = if (isSyntheticPhone) "" else rawEmail,
            phone = extractedPhone,
            avatarUrl = firebaseUser.photoUrl?.toString(),
            points = 0,
            rank = RankLevel.EXPLORER,
            role = UserRole.USER,
            emailVerified = firebaseUser.isEmailVerified
        )
    }
}
