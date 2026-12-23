import { formatScore } from "../../lib/format";
import type { MyAttempt } from "../../services/assessmentService";

/** How an attempt's score is worded in the learner's lists (My results, My learning). */
export const attemptScoreText = (item: MyAttempt): string => {
  if (item.offlineSync) return "No official score";
  if (item.status === "IN_PROGRESS" || item.score === null) return "No score yet";
  const score = formatScore(item.score, item.maxPoints);
  return item.status === "SUBMITTED" ? `${score} so far` : score;
};
