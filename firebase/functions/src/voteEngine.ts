export type VoteDecision = "approve" | "reject";
export type LocationStatus = "pending" | "approved" | "rejected";
export type RejectReason =
  | "duplicate"
  | "wrong_location"
  | "fake_spam"
  | "poor_info"
  | "other";

export const VALID_REJECT_REASONS: ReadonlySet<string> = new Set<RejectReason>([
  "duplicate",
  "wrong_location",
  "fake_spam",
  "poor_info",
  "other",
]);

export interface VoteEvaluationInput {
  voterUid: string;
  voterRole: string;
  voterRank: string;
  locationStatus: string;
  submittedBy: string;
  existingApproveVoters: string[];
  existingRejectVoters: string[];
  hasExistingVoteDoc: boolean;
  decision: string;
  reason?: string | null;
  explanation?: string | null;
}

export interface VoteEvaluationSuccess {
  ok: true;
  nextApproveVoters: string[];
  nextRejectVoters: string[];
  nextStatus: LocationStatus;
}

export interface VoteEvaluationFailure {
  ok: false;
  code:
    | "permission-denied"
    | "failed-precondition"
    | "already-exists"
    | "invalid-argument";
  message: string;
}

export type VoteEvaluationResult = VoteEvaluationSuccess | VoteEvaluationFailure;

export function evaluateVote(input: VoteEvaluationInput): VoteEvaluationResult {
  const isReviewer =
    input.voterRole === "reviewer" ||
    input.voterRole === "admin" ||
    input.voterRank === "TRUSTED" ||
    input.voterRank === "GUARDIAN";

  if (!isReviewer) {
    return {
      ok: false,
      code: "permission-denied",
      message: "Only community reviewers can vote on pending locations.",
    };
  }

  if (input.locationStatus !== "pending") {
    return {
      ok: false,
      code: "failed-precondition",
      message: "This location is no longer pending review.",
    };
  }

  if (input.submittedBy === input.voterUid) {
    return {
      ok: false,
      code: "permission-denied",
      message: "You cannot review your own location.",
    };
  }

  const alreadyVoted =
    input.hasExistingVoteDoc ||
    input.existingApproveVoters.includes(input.voterUid) ||
    input.existingRejectVoters.includes(input.voterUid);

  if (alreadyVoted) {
    return {
      ok: false,
      code: "already-exists",
      message: "You have already reviewed this location.",
    };
  }

  if (input.decision !== "approve" && input.decision !== "reject") {
    return {
      ok: false,
      code: "invalid-argument",
      message: "Invalid vote decision.",
    };
  }

  if (input.decision === "reject") {
    if (!input.reason || !VALID_REJECT_REASONS.has(input.reason)) {
      return {
        ok: false,
        code: "invalid-argument",
        message: "Please select a valid rejection reason.",
      };
    }
    if (!input.explanation || input.explanation.trim().length < 5) {
      return {
        ok: false,
        code: "invalid-argument",
        message: "Please provide an explanation for rejecting this location.",
      };
    }
  }

  const nextApproveVoters = Array.from(
    new Set(
      input.decision === "approve"
        ? [...input.existingApproveVoters, input.voterUid]
        : input.existingApproveVoters
    )
  );
  const nextRejectVoters = Array.from(
    new Set(
      input.decision === "reject"
        ? [...input.existingRejectVoters, input.voterUid]
        : input.existingRejectVoters
    )
  );

  // 2 distinct approvals -> approved; 2 distinct rejections -> rejected;
  // 1 approve + 1 reject -> remains pending until a 3rd distinct reviewer breaks the tie.
  let nextStatus: LocationStatus = "pending";
  if (nextApproveVoters.length >= 2) {
    nextStatus = "approved";
  } else if (nextRejectVoters.length >= 2) {
    nextStatus = "rejected";
  }

  return {
    ok: true,
    nextApproveVoters,
    nextRejectVoters,
    nextStatus,
  };
}
