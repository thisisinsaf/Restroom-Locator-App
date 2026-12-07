import * as admin from "firebase-admin";
import {
  onDocumentCreated,
  onDocumentUpdated,
  onDocumentWritten,
} from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  computeCappedAward,
  computeRankUpdate,
  DEFAULT_RANKING_CONFIG,
  RankingConfig,
} from "./rankingEngine";
import { evaluateVote } from "./voteEngine";
import {
  evaluateRateLimit,
  validateVoteRequestPayload,
  VOTE_RATE_LIMIT_MAX,
  VOTE_RATE_LIMIT_WINDOW_MS,
} from "./securityGuard";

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

async function loadRankingConfig(): Promise<RankingConfig> {
  try {
    const snap = await db.collection("config").doc("ranking").get();
    if (!snap.exists) return DEFAULT_RANKING_CONFIG;
    const d = snap.data() ?? {};
    return {
      pointsLocationApproved: Number(d.pointsLocationApproved ?? DEFAULT_RANKING_CONFIG.pointsLocationApproved),
      pointsRating: Number(d.pointsRating ?? DEFAULT_RANKING_CONFIG.pointsRating),
      pointsReport: Number(d.pointsReport ?? DEFAULT_RANKING_CONFIG.pointsReport),
      dailyRatingPointsCap: Number(d.dailyRatingPointsCap ?? DEFAULT_RANKING_CONFIG.dailyRatingPointsCap),
      dailyReportPointsCap: Number(d.dailyReportPointsCap ?? DEFAULT_RANKING_CONFIG.dailyReportPointsCap),
      reviewerMinPoints: Number(d.reviewerMinPoints ?? DEFAULT_RANKING_CONFIG.reviewerMinPoints),
      reviewerMinAccountAgeDays: Number(d.reviewerMinAccountAgeDays ?? DEFAULT_RANKING_CONFIG.reviewerMinAccountAgeDays),
      thresholds: {
        EXPLORER: Number(d.thresholds?.EXPLORER ?? DEFAULT_RANKING_CONFIG.thresholds.EXPLORER),
        CONTRIBUTOR: Number(d.thresholds?.CONTRIBUTOR ?? DEFAULT_RANKING_CONFIG.thresholds.CONTRIBUTOR),
        TRUSTED: Number(d.thresholds?.TRUSTED ?? DEFAULT_RANKING_CONFIG.thresholds.TRUSTED),
        GUARDIAN: Number(d.thresholds?.GUARDIAN ?? DEFAULT_RANKING_CONFIG.thresholds.GUARDIAN),
      },
    };
  } catch {
    return DEFAULT_RANKING_CONFIG;
  }
}

async function awardPointsServerSide(params: {
  uid: string;
  actionName: "location_approved" | "rating_created" | "report_created";
  basePoints: number;
  dailyCap: number;
  locationId: string;
  statCounterField: "locationsApproved" | "ratingsCount" | "reportsCount";
}): Promise<void> {
  const { uid, actionName, basePoints, dailyCap, locationId, statCounterField } = params;
  if (!uid) return;

  const config = await loadRankingConfig();
  const now = Date.now();
  const startOfUtcDay = now - (now % (24 * 60 * 60 * 1000));

  let earnedToday = 0;
  if (dailyCap > 0) {
    const txSnap = await db
      .collection("point_transactions")
      .where("userId", "==", uid)
      .where("actionName", "==", actionName)
      .where("createdAt", ">=", startOfUtcDay)
      .get();
    txSnap.forEach((doc) => {
      earnedToday += Number(doc.get("points") ?? 0);
    });
  }

  const awarded = computeCappedAward(basePoints, earnedToday, dailyCap);
  const userRef = db.collection("users").doc(uid);

  const outcome = await db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) return null;

    const u = userSnap.data() ?? {};
    const currentPoints = Number(u.points ?? 0);
    const currentRank = String(u.rank ?? "EXPLORER");
    const currentRole = String(u.role ?? "user");
    const createdAt = Number(u.createdAt ?? 0);
    const currentStat = Number(u[statCounterField] ?? 0);

    const rankOutcome = computeRankUpdate(
      currentPoints,
      currentRank,
      currentRole,
      createdAt,
      awarded,
      now,
      config
    );

    tx.update(userRef, {
      points: rankOutcome.nextPoints,
      rank: rankOutcome.nextRank,
      role: rankOutcome.nextRole,
      [statCounterField]: currentStat + 1,
      updatedAt: now,
    });

    if (awarded > 0) {
      const txRef = db.collection("point_transactions").doc();
      tx.set(txRef, {
        userId: uid,
        locationId,
        actionName,
        points: awarded,
        createdAt: now,
      });
    }

    return {
      ...rankOutcome,
      fcmToken: u.fcmToken as string | undefined,
    };
  });

  if (outcome && outcome.rankedUp) {
    const title = `Rank up: ${outcome.nextRank}!`;
    const body = outcome.promotedToReviewer
      ? `You reached ${outcome.nextPoints} points and unlocked the Community Review Queue!`
      : `Congratulations! You reached ${outcome.nextPoints} points.`;

    await db
      .collection("notifications")
      .doc(uid)
      .collection("items")
      .add({
        category: "personal",
        type: "rank_up",
        title,
        body,
        locationId,
        read: false,
        createdAt: now,
      });

    await sendFcmBestEffort(outcome.fcmToken, title, body, {
      type: "rank_up",
      rank: outcome.nextRank,
    });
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
 * Phase 9: Award capped points ONLY when a user creates a new rating (updates do not re-award).
 */
export const onRatingCreated = onDocumentCreated(
  "locations/{locationId}/ratings/{uid}",
  async (event) => {
    const config = await loadRankingConfig();
    await awardPointsServerSide({
      uid: event.params.uid,
      actionName: "rating_created",
      basePoints: config.pointsRating,
      dailyCap: config.dailyRatingPointsCap,
      locationId: event.params.locationId,
      statCounterField: "ratingsCount",
    });
  }
);

/**
 * Phase 9: Award capped points when a user submits a restroom issue report.
 */
export const onReportCreated = onDocumentCreated(
  "locations/{locationId}/reports/{reportId}",
  async (event) => {
    const reportedBy = String(event.data?.data()?.reportedBy ?? "");
    if (!reportedBy) return;
    const config = await loadRankingConfig();
    await awardPointsServerSide({
      uid: reportedBy,
      actionName: "report_created",
      basePoints: config.pointsReport,
      dailyCap: config.dailyReportPointsCap,
      locationId: event.params.locationId,
      statCounterField: "reportsCount",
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

  const validationError = validateVoteRequestPayload({
    locationId,
    decision,
    explanation,
  });
  if (validationError) {
    throw new HttpsError("invalid-argument", validationError);
  }

  const userRef = db.collection("users").doc(voterUid);
  const locationRef = db.collection("locations").doc(locationId);
  const voteRef = locationRef.collection("votes").doc(voterUid);
  const rateLimitRef = db.collection("rate_limits").doc(`${voterUid}_submitVote`);

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, locSnap, existingVoteSnap, rateSnap] = await Promise.all([
      tx.get(userRef),
      tx.get(locationRef),
      tx.get(voteRef),
      tx.get(rateLimitRef),
    ]);

    const now = Date.now();
    const prevRate = rateSnap.exists
      ? {
          windowStartMs: Number(rateSnap.get("windowStartMs") ?? 0),
          count: Number(rateSnap.get("count") ?? 0),
        }
      : null;
    const rateResult = evaluateRateLimit(
      prevRate,
      now,
      VOTE_RATE_LIMIT_MAX,
      VOTE_RATE_LIMIT_WINDOW_MS
    );
    if (!rateResult.allowed) {
      throw new HttpsError(
        "resource-exhausted",
        "Too many requests. Please wait a moment and try again."
      );
    }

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

    tx.set(rateLimitRef, rateResult.nextState);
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
 * Phase 8a & 9: When a new pending location is submitted, increment submitter's `locationsAdded`
 * (no points awarded until approved) and notify all reviewers.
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

    if (submittedBy) {
      await db
        .collection("users")
        .doc(submittedBy)
        .update({
          locationsAdded: admin.firestore.FieldValue.increment(1),
          updatedAt: Date.now(),
        })
        .catch(() => {});
    }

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
 * Phase 8b, 8c & 9: When a pending location transitions to `approved` or `rejected`,
 * notify the submitter (with rejection reasons if rejected) and award approval points server-side.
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
      const config = await loadRankingConfig();
      await awardPointsServerSide({
        uid: submittedBy,
        actionName: "location_approved",
        basePoints: config.pointsLocationApproved,
        dailyCap: 0,
        locationId,
        statCounterField: "locationsApproved",
      });

      type = "location_approved";
      title = "Your location was approved!";
      body = `${name} is now live on the map (+${config.pointsLocationApproved} pts).`;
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
