export type RankName = "EXPLORER" | "CONTRIBUTOR" | "TRUSTED" | "GUARDIAN";

export interface RankingConfig {
  pointsLocationApproved: number;
  pointsRating: number;
  pointsReport: number;
  dailyRatingPointsCap: number;
  dailyReportPointsCap: number;
  reviewerMinPoints: number;
  reviewerMinAccountAgeDays: number;
  thresholds: Record<RankName, number>;
}

export const DEFAULT_RANKING_CONFIG: RankingConfig = {
  pointsLocationApproved: 25,
  pointsRating: 5,
  pointsReport: 5,
  dailyRatingPointsCap: 25,
  dailyReportPointsCap: 15,
  reviewerMinPoints: 200,
  reviewerMinAccountAgeDays: 7,
  thresholds: {
    EXPLORER: 0,
    CONTRIBUTOR: 50,
    TRUSTED: 200,
    GUARDIAN: 500,
  },
};

export function rankFromPoints(
  points: number,
  config: RankingConfig = DEFAULT_RANKING_CONFIG
): RankName {
  if (points >= config.thresholds.GUARDIAN) return "GUARDIAN";
  if (points >= config.thresholds.TRUSTED) return "TRUSTED";
  if (points >= config.thresholds.CONTRIBUTOR) return "CONTRIBUTOR";
  return "EXPLORER";
}

export function isEligibleForReviewer(
  points: number,
  createdAtMs: number,
  nowMs: number,
  config: RankingConfig = DEFAULT_RANKING_CONFIG
): boolean {
  if (points < config.reviewerMinPoints) return false;
  const minAgeMs = config.reviewerMinAccountAgeDays * 24 * 60 * 60 * 1000;
  return createdAtMs > 0 && nowMs - createdAtMs >= minAgeMs;
}

export function computeCappedAward(
  basePoints: number,
  pointsAlreadyEarnedToday: number,
  dailyCap: number
): number {
  if (basePoints <= 0) return 0;
  if (dailyCap <= 0) return basePoints; // 0 means uncapped (e.g. approved locations)
  const remaining = Math.max(0, dailyCap - pointsAlreadyEarnedToday);
  return Math.min(basePoints, remaining);
}

export interface RankUpdateOutcome {
  nextPoints: number;
  nextRank: RankName;
  nextRole: string;
  rankedUp: boolean;
  promotedToReviewer: boolean;
}

export function computeRankUpdate(
  currentPoints: number,
  currentRank: string,
  currentRole: string,
  createdAtMs: number,
  awardedPoints: number,
  nowMs: number,
  config: RankingConfig = DEFAULT_RANKING_CONFIG
): RankUpdateOutcome {
  const nextPoints = Math.max(0, currentPoints + awardedPoints);
  const nextRank = rankFromPoints(nextPoints, config);
  const order: RankName[] = ["EXPLORER", "CONTRIBUTOR", "TRUSTED", "GUARDIAN"];
  const oldIdx = Math.max(0, order.indexOf(currentRank as RankName));
  const newIdx = order.indexOf(nextRank);
  const rankedUp = newIdx > oldIdx;

  let nextRole = currentRole || "user";
  let promotedToReviewer = false;
  if (
    nextRole === "user" &&
    isEligibleForReviewer(nextPoints, createdAtMs, nowMs, config)
  ) {
    nextRole = "reviewer";
    promotedToReviewer = true;
  }

  return {
    nextPoints,
    nextRank,
    nextRole,
    rankedUp,
    promotedToReviewer,
  };
}
