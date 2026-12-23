import { listMyAttempts, type MyAttempt } from "../../services/assessmentService";

/** Every attempt of the learner (optionally of one course), needed to count the attempts used across pages. */
export const allAttempts = async (courseId: string | undefined, signal: AbortSignal): Promise<MyAttempt[]> => {
  const all: MyAttempt[] = [];
  for (let page = 0; ; page++) {
    const result = await listMyAttempts({ courseId, page, size: 50 }, signal);
    all.push(...result.content);
    if (page + 1 >= result.page.totalPages) return all;
  }
};
