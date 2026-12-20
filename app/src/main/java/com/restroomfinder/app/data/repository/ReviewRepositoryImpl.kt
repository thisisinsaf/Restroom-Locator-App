package com.restroomfinder.app.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.RejectReason
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.Vote
import com.restroomfinder.app.domain.model.VoteDecision
import com.restroomfinder.app.domain.repository.ReviewRepository
import com.restroomfinder.app.util.AppResult
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val functions: FirebaseFunctions
) : ReviewRepository {

    override fun observePendingQueue(): Flow<List<RestroomLocation>> = callbackFlow {
        var hasDeliveredSnapshot = false
        val registration = firestore
            .collection(LocationRepositoryImpl.COLLECTION_LOCATIONS)
            .whereEqualTo("status", LocationStatus.PENDING.wireValue)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    if (!hasDeliveredSnapshot) {
                        hasDeliveredSnapshot = true
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                hasDeliveredSnapshot = true
                val list = snapshot.documents
                    .mapNotNull(::fromDocument)
                    .sortedByDescending { it.createdAt }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    override fun observeVotesForLocation(locationId: String): Flow<List<Vote>> = callbackFlow {
        val registration = firestore
            .collection(LocationRepositoryImpl.COLLECTION_LOCATIONS)
            .document(locationId)
            .collection("votes")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val votes = snapshot.documents.map { doc ->
                    Vote(
                        locationId = locationId,
                        reviewerId = doc.getString("reviewerId") ?: doc.id,
                        reviewerName = doc.getString("reviewerName").orEmpty(),
                        decision = VoteDecision.fromWire(doc.getString("decision")),
                        reason = doc.getString("reason")?.let(RejectReason::fromWire),
                        explanation = doc.getString("explanation").orEmpty(),
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }
                trySend(votes)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun hasReviewerVoted(locationId: String, reviewerUid: String): Boolean {
        return runCatching {
            val doc = firestore
                .collection(LocationRepositoryImpl.COLLECTION_LOCATIONS)
                .document(locationId)
                .collection("votes")
                .document(reviewerUid)
                .get()
                .await()
            doc.exists()
        }.getOrDefault(false)
    }

    override suspend fun submitVote(
        locationId: String,
        decision: VoteDecision,
        reason: RejectReason?,
        explanation: String
    ): AppResult<Unit> {
        return try {
            val payload = hashMapOf<String, Any?>(
                "locationId" to locationId,
                "decision" to decision.wireValue,
                "reason" to reason?.wireValue,
                "explanation" to explanation.trim()
            )
            functions
                .getHttpsCallable("submitVote")
                .call(payload)
                .await()
            AppResult.Success(Unit)
        } catch (e: FirebaseFunctionsException) {
            val safeMessage = when (e.code) {
                FirebaseFunctionsException.Code.ALREADY_EXISTS ->
                    "You have already reviewed this location"
                FirebaseFunctionsException.Code.PERMISSION_DENIED ->
                    "You do not have permission to review this location"
                FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                    "This location is no longer pending review"
                FirebaseFunctionsException.Code.INVALID_ARGUMENT ->
                    "Please provide a valid review decision and explanation"
                FirebaseFunctionsException.Code.UNAVAILABLE,
                FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                    AuthErrorMapper.NETWORK_ERROR_MESSAGE
                else -> AuthErrorMapper.GENERIC_ERROR_MESSAGE
            }
            AppResult.Error(safeMessage)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    private fun fromDocument(doc: DocumentSnapshot): RestroomLocation? {
        val accessibility = (doc.get("accessibility") as? List<*>)
            ?.mapNotNull { it?.toString()?.let(AccessibilityFeature::fromWire) }
            ?.toSet()
            ?: emptySet()

        val features = (doc.get("features") as? List<*>)
            ?.mapNotNull { it?.toString() }
            ?: emptyList()

        val photos = (doc.get("photos") as? List<*>)
            ?.mapNotNull { it?.toString() }
            ?: emptyList()

        val approveVoters = (doc.get("approveVoters") as? List<*>)
            ?.mapNotNull { it?.toString() }
            ?: emptyList()

        val rejectVoters = (doc.get("rejectVoters") as? List<*>)
            ?.mapNotNull { it?.toString() }
            ?: emptyList()

        return RestroomLocation(
            id = doc.id,
            name = doc.getString("name").orEmpty(),
            region = doc.getString("region").orEmpty(),
            category = doc.getString("category").orEmpty(),
            gender = GenderType.fromWire(doc.getString("gender")),
            accessibility = accessibility,
            features = features,
            directionsNote = doc.getString("directionsNote").orEmpty(),
            address = doc.getString("address").orEmpty(),
            lat = doc.getDouble("lat") ?: 0.0,
            lng = doc.getDouble("lng") ?: 0.0,
            photos = photos,
            status = LocationStatus.fromWire(doc.getString("status")),
            possibleDuplicateOf = doc.getString("possibleDuplicateOf"),
            submittedBy = doc.getString("submittedBy").orEmpty(),
            submitterName = doc.getString("submitterName").orEmpty(),
            approveVoters = approveVoters,
            rejectVoters = rejectVoters,
            avgRating = doc.getDouble("avgRating") ?: 0.0,
            ratingCount = (doc.getLong("ratingCount") ?: 0L).toInt(),
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }
}
