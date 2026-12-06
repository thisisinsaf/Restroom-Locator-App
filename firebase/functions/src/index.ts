import * as admin from "firebase-admin";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { evaluateVote } from "./voteEngine";

admin.initializeApp();
const db = admin.firestore();

/**
 * Phase 6: Recalculate avgRating and ratingCount whenever a user creates or updates
 * their single rating document at `locations/{locationId}/ratings/{uid}`.
 */
export const onRatingWritten = onDocumentWritten(
  "locations/{locationId}/ratings/{uid}",
  async (event) => {
    const locationId = event.params.locationId;
    const locationRef = db.collection("locations").doc(locationId);
    const ratingsCol = locationRef.collection("ratings");

    await db.runTransaction(async (tx) => {
      const ratingsSnap = await tx.get(ratingsCol);
      let sum = 0;
      let count = 0;

      ratingsSnap.forEach((doc) => {
        const stars = doc.get("stars");
        if (typeof stars === "number" && stars >= 1 && stars <= 5) {
          sum += stars;
          count += 1;
        }
      });

      const avgRating = count > 0 ? Math.round((sum / count) * 100) / 100 : 0;

      tx.update(locationRef, {
        avgRating,
        ratingCount: count,
        updatedAt: Date.now(),
      });
    });
  }
);

/**
 * Phase 7: Transactional community voting (`submitVote`).
 * Enforces:
 * - Only reviewers/admins may vote
 * - Submitter cannot vote on their own location
 * - One vote per distinct reviewer per location (`votes/{uid}` + voter arrays)
 * - 2 distinct approvals -> `approved`
 * - 2 distinct rejections -> `rejected` (mandatory reason + explanation)
 * - 1 approve + 1 reject -> remains `pending` until a 3rd distinct reviewer breaks the tie
 */
export const submitVote = onCall(async (request) => {
  const voterUid = request.auth?.uid;
  if (!voterUid) {
    throw new HttpsError("unauthenticated", "Please log in to submit a review.");
  }

  const locationId = String(request.data?.locationId ?? "").trim();
  const decision = String(request.data?.decision ?? "").trim().toLowerCase();
  const reason = request.data?.reason ? String(request.data.reason).trim().toLowerCase() : null;
  const explanation = String(request.data?.explanation ?? "").trim();

  if (!locationId) {
    throw new HttpsError("invalid-argument", "Location ID is required.");
  }

  const userRef = db.collection("users").doc(voterUid);
  const locationRef = db.collection("locations").doc(locationId);
  const voteRef = locationRef.collection("votes").doc(voterUid);

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, locSnap, existingVoteSnap] = await Promise.all([
      tx.get(userRef),
      tx.get(locationRef),
      tx.get(voteRef),
    ]);

    if (!locSnap.exists) {
      throw new HttpsError("not-found", "Location not found.");
    }

    const userData = userSnap.data() ?? {};
    const locData = locSnap.data() ?? {};

    const evaluation = evaluateVote({
      voterUid,
      voterRole: String(userData.role ?? "user"),
      voterRank: String(userData.rank ?? "EXPLORER"),
      locationStatus: String(locData.status ?? "pending"),
      submittedBy: String(locData.submittedBy ?? ""),
      existingApproveVoters: Array.isArray(locData.approveVoters) ? locData.approveVoters : [],
      existingRejectVoters: Array.isArray(locData.rejectVoters) ? locData.rejectVoters : [],
      hasExistingVoteDoc: existingVoteSnap.exists,
      decision,
      reason,
      explanation,
    });

    if (!evaluation.ok) {
      throw new HttpsError(evaluation.code, evaluation.message);
    }

    const now = Date.now();
    tx.set(voteRef, {
      locationId,
      reviewerId: voterUid,
      reviewerName: String(userData.name ?? "Reviewer"),
      decision,
      reason: decision === "reject" ? reason : null,
      explanation,
      createdAt: now,
    });

    tx.update(locationRef, {
      approveVoters: evaluation.nextApproveVoters,
      rejectVoters: evaluation.nextRejectVoters,
      status: evaluation.nextStatus,
      updatedAt: now,
    });

    return {
      status: evaluation.nextStatus,
      approveCount: evaluation.nextApproveVoters.length,
      rejectCount: evaluation.nextRejectVoters.length,
    };
  });

  return outcome;
});
