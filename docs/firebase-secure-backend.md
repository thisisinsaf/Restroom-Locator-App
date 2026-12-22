---
name: firebase-secure-backend
description: Use when designing or writing Firebase backend code for the Restroom Locator App (Firestore data model, security rules, Cloud Functions, Auth, Storage, FCM, rankings). Enforces server-side business rules, especially the 2-reviewer approval system, plus secure rules, validation, and testing.
---

# Firebase Secure Backend Standards

Core principle: **the client is untrusted.** Every business rule (voting,
status changes, ratings, points, notifications) is enforced in Firestore
Security Rules and Cloud Functions, never only in the app UI.

> **Project Coexistence Note (`restroomindhaka`):** The legacy Web app runs on
> **Firebase Realtime Database (RTDB)**. Never modify or overwrite RTDB rules
> or nodes from Android backend tasks. Cloud Firestore + Cloud Functions +
> Storage rules serve the Android app. Migrated photos may be Cloudinary
> `https://` URLs as well as Firebase Storage URLs.

## 1. Before writing code
1. Read `firebase/firestore.rules`, `firebase/storage.rules`,
   `firebase/functions/src/`, and the Android mappers first. Match existing
   names and structure.
2. Plan: list collections touched, rules affected, and tests to add.
3. Test locally against the **Firebase Emulator Suite** and `node --test`
   before deploying.

## 2. Data model (follow exactly)
- `users/{uid}`: `uid`, `name`, `email`, `avatarUrl`, `role` (`user|reviewer|admin`),
  `points`, `rank` (`EXPLORER|CONTRIBUTOR|TRUSTED|GUARDIAN`),
  `locationsAdded`, `locationsApproved`, `ratingsCount`, `reportsCount`,
  `fcmToken`, `emailVerified`, `createdAt`, `updatedAt`
- `locations/{id}`: `name`, `region`, `category`, `gender`
  (`male|female|unisex|family`), `accessibility[]`, `features[]`,
  `directionsNote`, `address`, `openingHours`, `isFree`, `lat`, `lng`,
  `geohash`, `photos[]`, `status` (`pending|approved|rejected`),
  `possibleDuplicateOf`, `submittedBy`, `submitterName`, `approveVoters[]`,
  `rejectVoters[]`, `avgRating`, `ratingCount`, `createdAt`, `updatedAt`
- `locations/{id}/votes/{reviewerUid}`: `decision`, `reason`, `explanation`,
  `createdAt` (document id = reviewer uid, so one vote per reviewer)
- `locations/{id}/ratings/{uid}`: `stars` (1–5), `comment`, `updatedAt`
  (id = uid, one per user)
- `locations/{id}/reports/{reportId}`: `type`
  (`dirty|closed|unsafe|wrong_info|other`), `description`, `reportedBy`,
  `createdAt`
- `notifications/{uid}/items/{itemId}`: `category` (`review_task|personal`),
  `type` (`pending_review|location_approved|location_rejected|rank_up`),
  `title`, `body`, `locationId`, `read`, `createdAt`
- `config/ranking`: point values, daily caps, reviewer eligibility, and rank thresholds
- `point_transactions/{txId}`: server-written audit log for daily-cap enforcement

## 3. Review system (critical, implement exactly)
`submitVote(locationId, decision, reason?, explanation?)` runs as a callable
Cloud Function inside a **Firestore transaction** (`voteEngine.ts`):

1. Require `request.auth`; load caller's user doc; require
   `role in ['reviewer', 'admin']` or `rank in ['TRUSTED', 'GUARDIAN']`.
2. Enforce per-user vote rate limit (`securityGuard.ts`).
3. Load the location; require `status == "pending"`.
4. Reject if `submittedBy == uid` (cannot review own submission).
5. Reject if `votes/{uid}` already exists (**one vote per reviewer**).
6. If `decision == "reject"`, require non-empty `reason` and `explanation`.
7. Write `votes/{uid}`; add `uid` to `approveVoters` or `rejectVoters`.
8. Decide status:
   - distinct approvals >= 2 and approvals > rejections -> `approved`
   - distinct rejections >= 2 and rejections > approvals -> `rejected`
   - otherwise stay `pending` (1 approve + 1 reject waits for a third vote)

Rules:
- A single reviewer can **never** approve or reject alone or twice.
- Only `status == "approved"` locations are publicly readable and shown on
  the map. Rejected and pending ones must never be.
- Clients can never write `status`, `approveVoters`, `rejectVoters`,
  `points`, `rank`, `avgRating`, `ratingCount`, or `role`.

## 4. Firestore Security Rules
- Start from **deny all**; allow only what is needed.
- Helper functions: `isSignedIn()`, `isOwner(uid)`, `isReviewer()`.
- `users/{uid}`: signed-in read; create only own doc with `role == 'user'`,
  `points == 0`, `rank == 'EXPLORER'`, `locationsApproved == 0`; update only
  `['name', 'avatarUrl', 'fcmToken', 'updatedAt']` (name 2–80 chars).
- `locations`: public read only if `resource.data.status == 'approved'`;
  submitter and reviewers may read pending ones; create only if signed in,
  `status == 'pending'`, `submittedBy == request.auth.uid`, valid required
  fields (`name`, `region`, `category`), valid enums, `lat`/`lng` in range,
  `photos.size() <= 5`, zeroed vote/rating fields. No client updates or deletes.
- `votes`, `point_transactions`, `config/ranking`, and notification creation:
  written by Cloud Functions only.
- `ratings/{uid}`: public read; owner may create/update `stars` (int 1–5) and
  `comment` (<= 300 chars).
- `notifications/{uid}/items/{itemId}`: owner read; owner may only update
  `read` to `true`.

## 5. Cloud Functions standards
- TypeScript, Node 20, `firebase-functions` v2, pure logic modules
  (`voteEngine.ts`, `rankingEngine.ts`, `securityGuard.ts`) separated from
  `index.ts` triggers for fast unit testing.
- Validate all inputs explicitly; throw `HttpsError` with generic messages
  (`invalid-argument`, `permission-denied`, `failed-precondition`,
  `resource-exhausted`). Never leak internal errors or stack traces.
- Use transactions for read-then-write flows (votes, rating averages, points).
- Triggers:
  - `onPendingLocationCreated`: increment `locationsAdded`, notify reviewers
    (`category: "review_task"`) + best-effort FCM push
  - `onRatingWritten` / `onRatingCreated`: recompute `avgRating` & `ratingCount`;
    award daily-capped rating points on create only
  - `onLocationStatusChanged`: notify submitter (include rejection reasons on
    rejection), award approval points & update rank/reviewer eligibility
  - `onReportCreated`: award daily-capped report points

## 6. Storage rules
- Avatars: `avatars/{uid}/{fileName}` — signed-in read; owner-only write/delete;
  max 5 MB; `image/jpeg` or `image/png`.
- Restroom photos: `locations/{locationId}/{fileName}` — public read;
  signed-in write; max 5 MB; `image/jpeg` or `image/png`; no client delete.

## 7. Indexes and performance
- Define required composite indexes in `firebase/firestore.indexes.json`
  (e.g. `point_transactions`: `userId + actionName + createdAt`;
  `locations`: `status + createdAt`).
- Avoid reading entire collections in functions; use indexed queries and
  batch writes.

## 8. Testing & Pre-finish checklist
- Run `npm run build && npm test` in `firebase/functions/`.
- Verify core invariants: single reviewer cannot approve/reject twice or alone,
  submitter cannot vote on own location, reject requires reason + explanation,
  1 approve + 1 reject stays pending, daily point caps hold, and rules deny
  unauthorized writes.
- Never commit `serviceAccountKey.json` or secrets.
