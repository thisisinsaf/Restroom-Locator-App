/**
 * One-time migration script: Firebase Realtime Database (Web) -> Cloud Firestore (Android)
 * Project: restroomindhaka
 *
 * Reads approved restrooms from RTDB `datacollection/regions/{region}/{category}/{placeId}`
 * (and optionally `pendingLocations/...` with --include-pending) plus `datacollection/images/{placeId}`,
 * and writes them into Firestore `locations/{docId}` matching Android's LocationRepositoryImpl schema.
 *
 * Safe to re-run: uses deterministic document IDs so running it twice updates in place without duplicates.
 *
 * Usage:
 *   1. Download Service Account Key from Firebase Console:
 *      Project Settings -> Service Accounts -> Generate new private key
 *      Save it as: firebase/scripts/serviceAccountKey.json  (DO NOT COMMIT THIS FILE)
 *   2. Preview without writing:
 *      node migrate_rtdb_to_firestore.js --dry-run
 *   3. Run live migration:
 *      node migrate_rtdb_to_firestore.js
 *   4. Optional: also migrate pending submissions:
 *      node migrate_rtdb_to_firestore.js --include-pending
 */

const fs = require("fs");
const path = require("path");

// Load firebase-admin from firebase/functions/node_modules if installed there, otherwise local node_modules
let admin;
try {
  admin = require(path.join(__dirname, "..", "functions", "node_modules", "firebase-admin"));
} catch {
  admin = require("firebase-admin");
}

const RTDB_URL = "https://restroomindhaka-default-rtdb.asia-southeast1.firebasedatabase.app";
const SERVICE_ACCOUNT_PATH = path.join(__dirname, "serviceAccountKey.json");

const args = new Set(process.argv.slice(2));
const DRY_RUN = args.has("--dry-run");
const INCLUDE_PENDING = args.has("--include-pending");

if (!fs.existsSync(SERVICE_ACCOUNT_PATH)) {
  console.error("\n[ERROR] Missing serviceAccountKey.json!");
  console.error(`Expected at: ${SERVICE_ACCOUNT_PATH}`);
  console.error("\nHow to get it:");
  console.error("  1. Open Firebase Console -> project 'restroomindhaka'");
  console.error("  2. Project Settings (gear icon) -> Service accounts");
  console.error("  3. Click 'Generate new private key' -> save as:");
  console.error(`     ${SERVICE_ACCOUNT_PATH}\n`);
  process.exit(1);
}

const serviceAccount = require(SERVICE_ACCOUNT_PATH);

admin.initializeApp({
  credential: admin.credential.cert(serviceAccount),
  databaseURL: RTDB_URL,
});

const rtdb = admin.database();
const firestore = admin.firestore();

// Standard base32 geohash encoder (matches Android GeoUtils)
const BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";
function encodeGeohash(lat, lng, precision = 7) {
  let idx = 0;
  let bit = 0;
  let evenBit = true;
  let geohash = "";
  let latMin = -90, latMax = 90;
  let lngMin = -180, lngMax = 180;

  while (geohash.length < precision) {
    if (evenBit) {
      const mid = (lngMin + lngMax) / 2;
      if (lng >= mid) {
        idx = idx * 2 + 1;
        lngMin = mid;
      } else {
        idx = idx * 2;
        lngMax = mid;
      }
    } else {
      const mid = (latMin + latMax) / 2;
      if (lat >= mid) {
        idx = idx * 2 + 1;
        latMin = mid;
      } else {
        idx = idx * 2;
        latMax = mid;
      }
    }
    evenBit = !evenBit;
    if (++bit === 5) {
      geohash += BASE32.charAt(idx);
      bit = 0;
      idx = 0;
    }
  }
  return geohash;
}

const CATEGORY_LABELS = {
  shoppingmall: "Shopping Mall",
  restaurant: "Restaurant",
  public: "Public",
  corporate: "Corporate",
  hotel: "Hotel",
  masjid: "Masjid",
  hospital: "Hospital",
  university: "University",
  park: "Park",
  normal: "Public",
};

function formatLabel(raw) {
  if (!raw || typeof raw !== "string") return "Other";
  const key = raw.trim().toLowerCase();
  if (CATEGORY_LABELS[key]) return CATEGORY_LABELS[key];
  return raw
    .trim()
    .replace(/[_-]+/g, " ")
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

function sanitizeDocId(regionKey, categoryKey, placeKey) {
  return `rtdb_${regionKey}_${categoryKey}_${placeKey}`
    .replace(/[^A-Za-z0-9_-]/g, "_")
    .slice(0, 120);
}

function extractUrls(place, extraImagesObj) {
  const urls = new Set();
  const addIfValid = (u) => {
    if (typeof u === "string" && /^https?:\/\//i.test(u.trim())) {
      urls.add(u.trim());
    }
  };

  if (place.details) {
    addIfValid(place.details.image);
    if (Array.isArray(place.details.images)) {
      place.details.images.forEach(addIfValid);
    } else if (place.details.images && typeof place.details.images === "object") {
      Object.values(place.details.images).forEach(addIfValid);
    }
  }

  if (extraImagesObj && typeof extraImagesObj === "object") {
    Object.values(extraImagesObj).forEach((item) => {
      if (typeof item === "string") addIfValid(item);
      else if (item && item.url) addIfValid(item.url);
    });
  }

  return Array.from(urls).slice(0, 5); // Android schema allows up to 5 photos
}

function mapFeaturesAndAccessibility(place) {
  const features = new Set();
  const accessibility = new Set();
  let isFree = true;
  let hasFemaleMention = false;
  let hasMaleMention = false;

  const inspectMap = (obj) => {
    if (!obj || typeof obj !== "object") return;
    for (const [rawKey, val] of Object.entries(obj)) {
      if (val !== true && val !== "true" && val !== "Yes") continue;
      const lower = rawKey.toLowerCase();
      features.add(formatLabel(rawKey));

      if (lower.includes("wheelchair") || lower.includes("disabled") || lower.includes("accessible")) {
        accessibility.add("wheelchair_access");
      }
      if (lower.includes("ramp") || lower.includes("step_free") || lower.includes("step-free")) {
        accessibility.add("step_free_entrance");
      }
      if (lower.includes("grab")) accessibility.add("grab_bars");
      if (lower.includes("wide")) accessibility.add("wide_door");
      if (lower.includes("paid") || lower.includes("fee") || lower.includes("charge")) {
        isFree = false;
      }
      if (lower.includes("women") || lower.includes("female") || lower.includes("ladies")) {
        hasFemaleMention = true;
      }
      if (lower.includes("men") && !lower.includes("women")) {
        hasMaleMention = true;
      }
    }
  };

  inspectMap(place.features);
  inspectMap(place.extra_features);

  const womenNotes =
    place.forWomen && typeof place.forWomen.notes === "string"
      ? place.forWomen.notes.trim()
      : "";
  const hasMeaningfulWomenNotes =
    womenNotes.length > 0 &&
    !/^(no information provided|not specified|n\/a|none)$/i.test(womenNotes);

  if (hasMeaningfulWomenNotes) {
    if (!/not available|no female|men only|male only/i.test(womenNotes)) {
      hasFemaleMention = true;
    }
  }

  let gender = "unisex";
  if (hasFemaleMention && !hasMaleMention) gender = "female";
  else if (hasMaleMention && !hasFemaleMention) gender = "male";

  return {
    features: Array.from(features),
    accessibility: Array.from(accessibility),
    isFree,
    gender,
    womenNotes: hasMeaningfulWomenNotes ? womenNotes : "",
  };
}

function buildFirestoreDoc(regionKey, categoryKey, placeKey, place, extraImages, defaultStatus) {
  const lat = Number(place.location?.latitude ?? place.latitude);
  const lng = Number(place.location?.longitude ?? place.longitude);

  if (!Number.isFinite(lat) || !Number.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
    return { skipped: true, reason: `Invalid coordinates (${lat}, ${lng})` };
  }

  const name = typeof place.name === "string" ? place.name.trim() : "";
  if (name.length < 2) {
    return { skipped: true, reason: "Missing or too-short name" };
  }

  const { features, accessibility, isFree, gender, womenNotes } = mapFeaturesAndAccessibility(place);

  const rawDirections =
    place.details && typeof place.details.directions === "string"
      ? place.details.directions.trim()
      : "";
  const cleanDirections =
    rawDirections && !/^(not specified|n\/a)$/i.test(rawDirections) ? rawDirections : "";

  const directionsParts = [];
  if (cleanDirections) directionsParts.push(cleanDirections);
  if (womenNotes) directionsParts.push(`For women: ${womenNotes}`);
  const directionsNote = directionsParts.join("\n").slice(0, 300);

  const rawStatus = typeof place.status === "string" ? place.status.trim().toLowerCase() : "";
  let status = defaultStatus;
  if (rawStatus === "approved" || rawStatus === "pending" || rawStatus === "rejected") {
    status = rawStatus;
  }

  const now = Date.now();
  const createdAt = typeof place.createdAt === "number" ? place.createdAt : now;

  return {
    skipped: false,
    docId: sanitizeDocId(regionKey, categoryKey, placeKey),
    data: {
      name: name.slice(0, 100),
      region: formatLabel(regionKey),
      category: formatLabel(place.category || categoryKey),
      gender,
      accessibility,
      features,
      directionsNote,
      address: typeof place.address === "string" ? place.address.trim().slice(0, 200) : "",
      openingHours: typeof place.openingHours === "string" ? place.openingHours.trim() : "",
      isFree,
      lat,
      lng,
      geohash: encodeGeohash(lat, lng, 7),
      photos: extractUrls(place, extraImages?.[placeKey]),
      status,
      possibleDuplicateOf: null,
      submittedBy: typeof place.addedBy === "string" && place.addedBy.trim() ? place.addedBy.trim() : "web_migration",
      submitterName: typeof place.addedByName === "string" && place.addedByName.trim() ? place.addedByName.trim() : "Web Contributor",
      approveVoters: [],
      rejectVoters: [],
      avgRating: 0.0,
      ratingCount: 0,
      createdAt,
      updatedAt: now,
    },
  };
}

async function collectFromNode(rootPath, defaultStatus, extraImages) {
  const snap = await rtdb.ref(rootPath).once("value");
  const regions = snap.val();
  if (!regions || typeof regions !== "object") {
    console.log(`[INFO] No data found at RTDB path: ${rootPath}`);
    return { docs: [], skipped: [] };
  }

  const docs = [];
  const skipped = [];

  for (const [regionKey, categories] of Object.entries(regions)) {
    if (!categories || typeof categories !== "object") continue;
    for (const [categoryKey, places] of Object.entries(categories)) {
      if (!places || typeof places !== "object") continue;
      for (const [placeKey, place] of Object.entries(places)) {
        if (!place || typeof place !== "object") continue;
        const result = buildFirestoreDoc(regionKey, categoryKey, placeKey, place, extraImages, defaultStatus);
        if (result.skipped) {
          skipped.push({ path: `${rootPath}/${regionKey}/${categoryKey}/${placeKey}`, reason: result.reason });
        } else {
          docs.push(result);
        }
      }
    }
  }

  return { docs, skipped };
}

async function run() {
  console.log(`\n=== RTDB -> Firestore Migration (${DRY_RUN ? "DRY RUN - NO WRITES" : "LIVE WRITE"}) ===`);

  const imagesSnap = await rtdb.ref("datacollection/images").once("value");
  const extraImages = imagesSnap.val() || {};

  const approved = await collectFromNode("datacollection/regions", "approved", extraImages);
  const allDocs = [...approved.docs];
  const allSkipped = [...approved.skipped];

  if (INCLUDE_PENDING) {
    const pending = await collectFromNode("pendingLocations", "pending", extraImages);
    allDocs.push(...pending.docs);
    allSkipped.push(...pending.skipped);
  }

  console.log(`\nFound ${allDocs.length} valid restroom(s) to migrate.`);
  if (allSkipped.length > 0) {
    console.log(`Skipped ${allSkipped.length} invalid entry/entries:`);
    allSkipped.slice(0, 10).forEach((s) => console.log(`  - ${s.path}: ${s.reason}`));
  }

  if (DRY_RUN) {
    console.log("\nSample converted documents (first 2):");
    console.log(JSON.stringify(allDocs.slice(0, 2), null, 2));
    console.log("\nDry run complete. Re-run without --dry-run to write to Firestore.\n");
    process.exit(0);
  }

  // Write to Firestore in batches of 400 (Firestore max is 500)
  const BATCH_SIZE = 400;
  let written = 0;

  for (let i = 0; i < allDocs.length; i += BATCH_SIZE) {
    const chunk = allDocs.slice(i, i + BATCH_SIZE);
    const batch = firestore.batch();
    for (const item of chunk) {
      const ref = firestore.collection("locations").doc(item.docId);
      batch.set(ref, item.data, { merge: true });
    }
    await batch.commit();
    written += chunk.length;
    console.log(`  Committed ${written}/${allDocs.length} locations...`);
  }

  console.log(`\nMigration complete! ${written} restroom(s) are now in Firestore 'locations'.\n`);
  process.exit(0);
}

run().catch((err) => {
  console.error("\n[ERROR] Migration failed:", err);
  process.exit(1);
});
