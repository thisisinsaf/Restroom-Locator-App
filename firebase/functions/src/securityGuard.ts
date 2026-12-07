/**
 * Phase 11: Server-side rate limiting and input validation helpers for Cloud Functions.
 */
export interface RateLimitState {
  windowStartMs: number;
  count: number;
}

export interface RateLimitResult {
  allowed: boolean;
  nextState: RateLimitState;
}

export const VOTE_RATE_LIMIT_MAX = 20;
export const VOTE_RATE_LIMIT_WINDOW_MS = 60_000;
export const MAX_EXPLANATION_LENGTH = 300;
export const MAX_LOCATION_ID_LENGTH = 128;

export function evaluateRateLimit(
  previous: RateLimitState | null,
  nowMs: number,
  maxRequests: number,
  windowMs: number
): RateLimitResult {
  if (!previous || nowMs - previous.windowStartMs >= windowMs) {
    return {
      allowed: true,
      nextState: { windowStartMs: nowMs, count: 1 },
    };
  }
  if (previous.count >= maxRequests) {
    return {
      allowed: false,
      nextState: previous,
    };
  }
  return {
    allowed: true,
    nextState: { windowStartMs: previous.windowStartMs, count: previous.count + 1 },
  };
}

export function validateVoteRequestPayload(input: {
  locationId: string;
  decision: string;
  explanation: string;
}): string | null {
  if (!input.locationId || input.locationId.length > MAX_LOCATION_ID_LENGTH) {
    return "Invalid location identifier.";
  }
  if (!/^[a-zA-Z0-9_-]+$/.test(input.locationId)) {
    return "Invalid location identifier format.";
  }
  if (input.decision !== "approve" && input.decision !== "reject") {
    return "Vote decision must be approve or reject.";
  }
  if (input.explanation.length > MAX_EXPLANATION_LENGTH) {
    return `Explanation must be at most ${MAX_EXPLANATION_LENGTH} characters.`;
  }
  return null;
}
