import { useState } from "react";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { useOnline } from "../../hooks/useOnline";
import { plural } from "../../lib/format";
import { listComments, postComment, type Comment } from "../../services/communityService";
import { listLearners } from "../../services/instructorService";
import { getEnrolment } from "../../services/learningService";
import { useAuth } from "../../useAuth";
import CommentForm from "./CommentForm";
import CommentItem from "./CommentItem";
import NeedsConnection from "./NeedsConnection";

const PAGE_SIZE = 20;

const Threads = ({ courseId, lessonId, userId, isAdmin }: { courseId: string; lessonId: string; userId: string; isAdmin: boolean }) => {
  const [page, setPage] = useState(0);
  const [replyTo, setReplyTo] = useState<string | null>(null);
  const comments = useAsync((signal) => listComments(lessonId, { page, size: PAGE_SIZE }, signal), [lessonId, page], { keepPreviousData: true });
  // The comment answers carry no permissions. Only the course team may read the learner list, so a successful read
  // is how the app knows to offer moderation. Course staff are never enrolled, so enrolled learners are not asked.
  // The server checks every delete again.
  const team = useAsync(
    async (signal) => {
      if (isAdmin) return true;
      const enrolment = await getEnrolment(courseId, signal);
      if (enrolment && enrolment.status !== "DROPPED") return false;
      await listLearners(courseId, { page: 0, size: 1 }, signal);
      return true;
    },
    [courseId, isAdmin],
  );
  const moderator = team.data === true;
  const result = comments.data;
  // Removing the last row of a later page leaves it empty: go back one.
  if (!comments.loading && result && result.content.length === 0 && page > 0) setPage(page - 1);

  const authorOf = (comment: Comment, root: Comment) => {
    if (comment.authorId === userId) return "You";
    return comment !== root && comment.authorId === root.authorId ? "Thread starter" : "Course participant";
  };

  // New threads are appended at the end (oldest first), so go to the page that holds the new one.
  const postThread = async (content: string) => {
    await postComment(lessonId, content);
    const last = Math.floor((result?.page.totalElements ?? 0) / PAGE_SIZE);
    if (last === page) comments.reload();
    else setPage(last);
  };

  return (
    <div className="space-y-4">
      {comments.loading && !result && <Spinner label="Loading the discussion" />}
      {comments.error !== undefined && <ErrorMessage error={comments.error} onRetry={comments.reload} />}
      {result && result.content.length === 0 && comments.error === undefined && (
        <p className="rounded-xl border border-dashed border-gray-300 bg-white p-5 text-sm text-gray-700">
          No comments yet. Ask a question or share a note about this lesson.
        </p>
      )}
      {result && result.content.length > 0 && (
        <>
          <p className="text-sm text-gray-700">{plural(result.page.totalElements, "thread")}, oldest first</p>
          <ul className="space-y-3">
            {result.content.map((root) => (
              <li key={root.id} className="rounded-xl border border-gray-200 bg-white p-4">
                <CommentItem comment={root} userId={userId} moderator={moderator} author={authorOf(root, root)} onReply={() => setReplyTo(root.id)} onChanged={comments.reload} />
                {(root.replies.length > 0 || replyTo === root.id) && (
                  <ul aria-label="Replies" className="mt-3 space-y-3 border-l-2 border-gray-200 pl-4">
                    {root.replies.map((reply) => (
                      <li key={reply.id}>
                        <CommentItem comment={reply} userId={userId} moderator={moderator} author={authorOf(reply, root)} onChanged={comments.reload} />
                      </li>
                    ))}
                    {replyTo === root.id && (
                      <li>
                        <CommentForm
                          userId={userId}
                          draftName={`reply:${root.id}`}
                          label="Your reply"
                          submitLabel="Post reply"
                          autoFocus
                          onCancel={() => setReplyTo(null)}
                          onSubmit={async (content) => {
                            await postComment(lessonId, content, root.id);
                            setReplyTo(null);
                            comments.reload();
                          }}
                        />
                      </li>
                    )}
                  </ul>
                )}
              </li>
            ))}
          </ul>
          <Pagination page={result.page} onChange={setPage} />
        </>
      )}
      <CommentForm userId={userId} draftName={`thread:${lessonId}`} label="Add to the discussion" submitLabel="Post comment" onSubmit={postThread} />
    </div>
  );
};

/** Discussion of one lesson. Mount it with `key={lessonId}` so nothing carries over between lessons. */
const LessonDiscussion = ({ courseId, lessonId }: { courseId: string; lessonId: string }) => {
  const { user, isAdmin, isOfflineSession } = useAuth();
  const online = useOnline();
  if (!user) return null;
  return (
    <section id="discussion" aria-labelledby="discussion-heading" className="space-y-4">
      <h2 id="discussion-heading" className="text-xl font-bold text-gray-900">Discussion</h2>
      {!online || isOfflineSession ? (
        <NeedsConnection what="Discussions" />
      ) : (
        <Threads key={user.id} courseId={courseId} lessonId={lessonId} userId={user.id} isAdmin={isAdmin} />
      )}
    </section>
  );
};

export default LessonDiscussion;
