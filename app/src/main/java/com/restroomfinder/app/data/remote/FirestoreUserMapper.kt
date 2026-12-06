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

        return User(
            uid = doc.id.ifBlank { fallbackFirebaseUser?.uid.orEmpty() },
            name = doc.getString("name") ?: fallbackFirebaseUser?.displayName.orEmpty(),
            email = doc.getString("email") ?: fallbackFirebaseUser?.email.orEmpty(),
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

    fun fallbackFromFirebaseUser(firebaseUser: FirebaseUser): User = User(
        uid = firebaseUser.uid,
        name = firebaseUser.displayName.orEmpty(),
        email = firebaseUser.email.orEmpty(),
        avatarUrl = firebaseUser.photoUrl?.toString(),
        points = 0,
        rank = RankLevel.EXPLORER,
        role = UserRole.USER,
        emailVerified = firebaseUser.isEmailVerified
    )
}
