import * as admin from "firebase-admin";
import { onDocumentWritten } from "firebase-functions/v2/firestore";

admin.initializeApp();
const db = admin.firestore();

/**
 * Phase 6: Recalculate avgRating and ratingCount whenever a user creates or updates
 * their single rating document at `locations/{locationId}/ratings/{uid}`.
 * Clients cannot write avgRating/ratingCount directly — only this function can.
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
