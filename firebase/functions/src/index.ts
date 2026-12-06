import * as admin from "firebase-admin";
import {
  onDocumentCreated,
  onDocumentUpdated,
  onDocumentWritten,
} from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { evaluateVote } from "./voteEngine";

admin.initializeApp();
const db = admin.firestore();

async function sendFcmBestEffort(
  fcmToken: string | undefined | null,
  title: string,
  body: string,
  data: Record<string, string>
): Promise<void> {
  if (!fcmToken || fcmToken.trim().length === 0) return;
  try {
    await admin.messaging().send({
      token: fcmToken,
      notification: { title, body },
      data,
    });
  } catch {
    // Ignore invalid/expired tokens in best-effort push delivery
  }
}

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

/**
 * Phase 8a: When a new pending location is submitted, notify all reviewers (excluding submitter).
 */
export const onLocationCreated = onDocumentCreated(
  "locations/{locationId}",
  async (event) => {
    const data = event.data?.data();
    if (!data || data.status !== "pending") return;

    const locationId = event.params.locationId;
    const name = String(data.name ?? "New restroom");
    const region = String(data.region ?? "");
    const submittedBy = String(data.submittedBy ?? "");

    const reviewersSnap = await db
      .collection("users")
      .where("role", "in", ["reviewer", "admin"])
      .get();

    const now = Date.now();
    const title = "New pending location";
    const body = region
      ? `${name} (${region}) needs community review.`
      : `${name} needs community review.`;

    const batch = db.batch();
    const pushPromises: Promise<void>[] = [];

    reviewersSnap.forEach((doc) => {
      if (doc.id === submittedBy) return;
      const notifRef = db
        .collection("notifications")
        .doc(doc.id)
        .collection("items")
        .doc();

      batch.set(notifRef, {
        category: "review_task",
        type: "pending_review",
        title,
        body,
        locationId,
        read: false,
        createdAt: now,
      });

      const token = doc.get("fcmToken");
      pushPromises.push(
        sendFcmBestEffort(token, title, body, {
          type: "pending_review",
          locationId,
        })
      );
    });

    await batch.commit();
    await Promise.all(pushPromises);
  }
);

/**
 * Phase 8b & 8c: When a pending location transitions to `approved` or `rejected`,
 * notify the submitter (including rejection reasons if rejected).
 */
export const onLocationStatusChanged = onDocumentUpdated(
  "locations/{locationId}",
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;
    if (before.status !== "pending" || before.status === after.status) return;

    const locationId = event.params.locationId;
    const submittedBy = String(after.submittedBy ?? "");
    if (!submittedBy) return;

    const name = String(after.name ?? "Your restroom submission");
    const now = Date.now();

    let type: string;
    let title: string;
    let body: string;

    if (after.status === "approved") {
      type = "location_approved";
      title = "Your location was approved!";
      body = `${name} is now live on the map.`;
    } else if (after.status === "rejected") {
      type = "location_rejected";
      title = "Your location was rejected";

      const rejectVotesSnap = await db
        .collection("locations")
        .doc(locationId)
        .collection("votes")
        .where("decision", "==", "reject")
        .get();

      const reasons: string[] = [];
      rejectVotesSnap.forEach((vDoc) => {
        const reason = String(vDoc.get("reason") ?? "").replace(/_/g, " ");
        const explanation = String(vDoc.get("explanation") ?? "").trim();
        const combined = [reason, explanation].filter(Boolean).join(": ");
        if (combined) reasons.push(combined);
      });

      const reasonSummary =
        reasons.length > 0 ? reasons.join(" | ") : "Did not meet community guidelines.";
      body = `${name} was not approved. Reasons: ${reasonSummary}`;
    } else {
      return;
    }

    await db
      .collection("notifications")
      .doc(submittedBy)
      .collection("items")
      .add({
        category: "personal",
        type,
        title,
        body,
        locationId,
        read: false,
        createdAt: now,
      });

    const userSnap = await db.collection("users").doc(submittedBy).get();
    await sendFcmBestEffort(userSnap.get("fcmToken"), title, body, {
      type,
      locationId,
    });
  }
);
