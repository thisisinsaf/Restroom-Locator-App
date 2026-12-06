package com.restroomfinder.app.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.restroomfinder.app.BuildConfig
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.AccessibilityFeature
import com.restroomfinder.app.domain.model.GenderType
import com.restroomfinder.app.domain.model.LocationStatus
import com.restroomfinder.app.domain.model.Rating
import com.restroomfinder.app.domain.model.ReportIssueType
import com.restroomfinder.app.domain.model.RestroomLocation
import com.restroomfinder.app.domain.model.WalkingRoute
import com.restroomfinder.app.domain.repository.LocationRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val okHttpClient: OkHttpClient
) : LocationRepository {

    companion object {
        const val COLLECTION_LOCATIONS = "locations"
        private const val DUPLICATE_RADIUS_METERS = 50.0
    }

    override fun observeApprovedLocations(): Flow<List<RestroomLocation>> = callbackFlow {
        val registration = firestore
            .collection(COLLECTION_LOCATIONS)
            .whereEqualTo("status", LocationStatus.APPROVED.wireValue)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    if (BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR) {
                        trySend(DEBUG_SAMPLE_APPROVED_LOCATIONS)
                    } else {
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val approved = snapshot.documents
                    .mapNotNull(::fromDocument)
                    .filter { it.status == LocationStatus.APPROVED }

                if (approved.isEmpty() && BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR) {
                    trySend(DEBUG_SAMPLE_APPROVED_LOCATIONS)
                } else {
                    trySend(approved)
                }
            }

        awaitClose { registration.remove() }
    }

    override fun observeLocationById(locationId: String): Flow<RestroomLocation?> = callbackFlow {
        val registration = firestore
            .collection(COLLECTION_LOCATIONS)
            .document(locationId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) {
                    val fallback = if (BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR) {
                        DEBUG_SAMPLE_APPROVED_LOCATIONS.firstOrNull { it.id == locationId }
                    } else {
                        null
                    }
                    trySend(fallback)
                } else {
                    trySend(fromDocument(snapshot))
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeLocationRatings(locationId: String): Flow<List<Rating>> = callbackFlow {
        val registration = firestore
            .collection(COLLECTION_LOCATIONS)
            .document(locationId)
            .collection("ratings")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val ratings = snapshot.documents.map { doc ->
                    Rating(
                        locationId = locationId,
                        userId = doc.id,
                        stars = (doc.getLong("stars") ?: 5L).toInt(),
                        comment = doc.getString("comment").orEmpty(),
                        createdAt = doc.getLong("createdAt") ?: 0L,
                        updatedAt = doc.getLong("updatedAt") ?: 0L
                    )
                }
                trySend(ratings)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun getUserRating(locationId: String, uid: String): Rating? {
        return runCatching {
            val doc = firestore
                .collection(COLLECTION_LOCATIONS)
                .document(locationId)
                .collection("ratings")
                .document(uid)
                .get()
                .await()
            if (!doc.exists()) return null
            Rating(
                locationId = locationId,
                userId = uid,
                stars = (doc.getLong("stars") ?: 5L).toInt(),
                comment = doc.getString("comment").orEmpty(),
                createdAt = doc.getLong("createdAt") ?: 0L,
                updatedAt = doc.getLong("updatedAt") ?: 0L
            )
        }.getOrNull()
    }

    override suspend fun submitLocation(
        location: RestroomLocation,
        compressedPhotos: List<ByteArray>
    ): AppResult<String> {
        return try {
            val docRef = firestore.collection(COLLECTION_LOCATIONS).document()
            val locationId = docRef.id
            val uploadedUrls = mutableListOf<String>()

            compressedPhotos.forEachIndexed { idx, bytes ->
                val ref = storage.reference.child("locations/$locationId/photo_$idx.jpg")
                ref.putBytes(bytes).await()
                uploadedUrls.add(ref.downloadUrl.await().toString())
            }

            val now = System.currentTimeMillis()
            val data = mapOf(
                "name" to location.name.trim(),
                "region" to location.region.trim(),
                "category" to location.category.trim(),
                "gender" to location.gender.wireValue,
                "accessibility" to location.accessibility.map { it.wireValue },
                "features" to location.features,
                "directionsNote" to location.directionsNote.trim(),
                "address" to location.address.trim(),
                "openingHours" to location.openingHours.trim(),
                "isFree" to location.isFree,
                "lat" to location.lat,
                "lng" to location.lng,
                "geohash" to location.geohash,
                "photos" to uploadedUrls,
                "status" to LocationStatus.PENDING.wireValue,
                "possibleDuplicateOf" to location.possibleDuplicateOf,
                "submittedBy" to location.submittedBy,
                "submitterName" to location.submitterName,
                "approveVoters" to emptyList<String>(),
                "rejectVoters" to emptyList<String>(),
                "avgRating" to 0.0,
                "ratingCount" to 0,
                "createdAt" to now,
                "updatedAt" to now
            )
            docRef.set(data).await()
            AppResult.Success(locationId)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun findPotentialDuplicates(
        name: String,
        lat: Double,
        lng: Double
    ): List<RestroomLocation> {
        return runCatching {
            val snapshot = firestore
                .collection(COLLECTION_LOCATIONS)
                .whereEqualTo("status", LocationStatus.APPROVED.wireValue)
                .get()
                .await()
            val normalizedName = name.trim().lowercase()
            snapshot.documents.mapNotNull(::fromDocument).filter { loc ->
                val dist = GeoUtils.distanceMeters(lat, lng, loc.lat, loc.lng)
                dist <= DUPLICATE_RADIUS_METERS &&
                    (loc.name.trim().lowercase() == normalizedName || dist <= 15.0)
            }
        }.getOrDefault(emptyList())
    }

    override suspend fun submitOrUpdateRating(
        locationId: String,
        uid: String,
        stars: Int,
        comment: String
    ): AppResult<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val data = mapOf(
                "stars" to stars.coerceIn(1, 5),
                "comment" to comment.trim(),
                "updatedAt" to now
            )
            firestore
                .collection(COLLECTION_LOCATIONS)
                .document(locationId)
                .collection("ratings")
                .document(uid)
                .set(data)
                .await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun submitReport(
        locationId: String,
        uid: String,
        issueType: ReportIssueType,
        description: String
    ): AppResult<Unit> {
        return try {
            val data = mapOf(
                "type" to issueType.wireValue,
                "description" to description.trim(),
                "reportedBy" to uid,
                "createdAt" to System.currentTimeMillis()
            )
            firestore
                .collection(COLLECTION_LOCATIONS)
                .document(locationId)
                .collection("reports")
                .add(data)
                .await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun getWalkingRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double
    ): AppResult<WalkingRoute> = withContext(Dispatchers.IO) {
        val token = BuildConfig.MAPBOX_ACCESS_TOKEN
        if (token.isBlank() || token.contains("YOUR_MAPBOX")) {
            return@withContext AppResult.Error("Map service token is not configured yet")
        }

        val url = "https://api.mapbox.com/directions/v5/mapbox/walking/" +
            "$originLng,$originLat;$destLng,$destLat" +
            "?geometries=geojson&overview=full&steps=true&access_token=$token"

        try {
            val request = Request.Builder().url(url).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful || bodyStr.isBlank()) {
                    return@withContext AppResult.Error("Could not calculate walking route")
                }
                val root = JSONObject(bodyStr)
                val routes = root.optJSONArray("routes")
                if (routes == null || routes.length() == 0) {
                    return@withContext AppResult.Error("No walking route found")
                }
                val routeObj = routes.getJSONObject(0)
                val distance = routeObj.optDouble("distance", 0.0)
                val duration = routeObj.optDouble("duration", 0.0)

                val coordsJson = routeObj.getJSONObject("geometry").getJSONArray("coordinates")
                val coords = buildList {
                    for (i in 0 until coordsJson.length()) {
                        val pt = coordsJson.getJSONArray(i)
                        // GeoJSON is [lng, lat]; WalkingRoute stores (lat, lng)
                        add(pt.getDouble(1) to pt.getDouble(0))
                    }
                }

                val steps = buildList {
                    val legs = routeObj.optJSONArray("legs")
                    if (legs != null && legs.length() > 0) {
                        val stepsArr = legs.getJSONObject(0).optJSONArray("steps")
                        if (stepsArr != null) {
                            for (i in 0 until stepsArr.length()) {
                                val instruction = stepsArr.getJSONObject(i)
                                    .optJSONObject("maneuver")
                                    ?.optString("instruction")
                                    .orEmpty()
                                if (instruction.isNotBlank()) add(instruction)
                            }
                        }
                    }
                }

                AppResult.Success(
                    WalkingRoute(
                        coordinates = coords,
                        distanceMeters = distance,
                        durationSeconds = duration,
                        steps = steps
                    )
                )
            }
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    private fun fromDocument(doc: DocumentSnapshot): RestroomLocation? {
        val lat = doc.getDouble("lat") ?: return null
        val lng = doc.getDouble("lng") ?: return null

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
            openingHours = doc.getString("openingHours").orEmpty(),
            isFree = doc.getBoolean("isFree") ?: true,
            lat = lat,
            lng = lng,
            geohash = doc.getString("geohash").orEmpty(),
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

/**
 * Debug-only Dhaka sample approved restrooms shown only when running in debug emulator mode
 * and Firestore has no seeded documents yet.
 */
internal val DEBUG_SAMPLE_APPROVED_LOCATIONS = listOf(
    RestroomLocation(
        id = "dhaka_gulshan_1",
        name = "Gulshan 2 Circle Public Restroom",
        region = "Gulshan",
        category = "Public",
        gender = GenderType.FEMALE,
        accessibility = setOf(
            AccessibilityFeature.WHEELCHAIR_ACCESS,
            AccessibilityFeature.STEP_FREE_ENTRANCE,
            AccessibilityFeature.GRAB_BARS
        ),
        features = listOf("Soap", "Tissue", "Attendant", "Well-lit"),
        directionsNote = "Next to the north walkway near Gulshan 2 roundabout.",
        address = "Gulshan Avenue, Dhaka 1212",
        openingHours = "07:00 AM – 10:00 PM",
        isFree = true,
        lat = 23.7946,
        lng = 90.4143,
        status = LocationStatus.APPROVED,
        avgRating = 4.5,
        ratingCount = 24
    ),
    RestroomLocation(
        id = "dhaka_banani_1",
        name = "Banani Road 11 Mall Washroom",
        region = "Banani",
        category = "Shopping Mall",
        gender = GenderType.UNISEX,
        accessibility = setOf(
            AccessibilityFeature.WHEELCHAIR_ACCESS,
            AccessibilityFeature.WIDE_DOOR,
            AccessibilityFeature.ACCESSIBLE_STALL
        ),
        features = listOf("Soap", "Hand dryer", "Baby changing", "Free entry"),
        directionsNote = "Ground floor behind the main elevator lobby.",
        address = "Road 11, Banani, Dhaka 1213",
        openingHours = "10:00 AM – 10:00 PM",
        isFree = true,
        lat = 23.7937,
        lng = 90.4066,
        status = LocationStatus.APPROVED,
        avgRating = 4.3,
        ratingCount = 18
    ),
    RestroomLocation(
        id = "dhaka_badda_1",
        name = "Middle Badda Link Road Restroom",
        region = "Badda",
        category = "Public",
        gender = GenderType.MALE,
        accessibility = setOf(AccessibilityFeature.STEP_FREE_ENTRANCE),
        features = listOf("Running water", "Soap"),
        directionsNote = "Beside the Badda Link Road bus bay.",
        address = "Pragati Sarani, Badda, Dhaka 1212",
        openingHours = "06:00 AM – 11:00 PM",
        isFree = true,
        lat = 23.7806,
        lng = 90.4254,
        status = LocationStatus.APPROVED,
        avgRating = 3.9,
        ratingCount = 11
    ),
    RestroomLocation(
        id = "dhaka_dhanmondi_1",
        name = "Dhanmondi Lake Rabindra Sarobar Restroom",
        region = "Dhanmondi",
        category = "Park",
        gender = GenderType.FAMILY,
        accessibility = setOf(
            AccessibilityFeature.WHEELCHAIR_ACCESS,
            AccessibilityFeature.STEP_FREE_ENTRANCE,
            AccessibilityFeature.GRAB_BARS,
            AccessibilityFeature.ACCESSIBLE_STALL
        ),
        features = listOf("Soap", "Tissue", "Family stall", "Clean"),
        directionsNote = "East side of Rabindra Sarobar amphitheatre.",
        address = "Road 8A, Dhanmondi, Dhaka 1209",
        openingHours = "06:00 AM – 09:30 PM",
        isFree = true,
        lat = 23.7461,
        lng = 90.3742,
        status = LocationStatus.APPROVED,
        avgRating = 4.6,
        ratingCount = 32
    )
)
