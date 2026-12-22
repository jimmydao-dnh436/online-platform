import { useState } from "react";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { useToast } from "../../components/ui/useToast";
import { formatDateTime } from "../../lib/format";
import { ApiError, errorMessage, isCode } from "../../services/errors";
import { deleteComment, editComment, reportComment, type Comment } from "../../services/communityService";
import CommentForm from "./CommentForm";

interface CommentItemProps {
  comment: Comment;
  userId: string;
  /** Course team or administrator: may delete the comments of other people. */
  moderator: boolean;
  /** The only description of an author the API allows: "You", "Thread starter" or "Course participant". */
  author: string;
  /** Present on root comments only; replies cannot be replied to. */
  onReply?: () => void;
  onChanged: () => void;
}

const dialogError = (err: unknown) => (err instanceof ApiError || !(err instanceof Error) ? errorMessage(err) : err.message);

const CommentItem = ({ comment, userId, moderator, author, onReply, onChanged }: CommentItemProps) => {
  const toast = useToast();
  const [mode, setMode] = useState<"view" | "edit" | "delete" | "report">("view");
  const own = comment.authorId === userId;
  const when = formatDateTime(comment.createdAt);
  const context = `${own ? "your comment" : "comment"} from ${when}`;
  const close = () => setMode("view");

  // Somebody else may have removed it meanwhile; reload so the screen matches.
  const gone = (err: unknown) => {
    if (isCode(err, "COMMENT_NOT_FOUND")) onChanged();
  };

  const remove = async () => {
    try {
      await deleteComment(comment.id);
    } catch (err) {
      gone(err);
      throw err;
    }
    close();
    toast.show("Comment deleted.", "success");
    onChanged();
  };

  const report = async (reason: string) => {
    if (!reason.trim()) throw new Error("Say why you are reporting this comment.");
    await reportComment(comment.id, reason.trim());
    close();
    toast.show("Report sent to the administrators.", "success");
  };

  return (
    <article aria-label={`${author}, ${when}`} className="space-y-2">
      <p className="text-sm text-gray-700">
        <span className="font-semibold text-gray-900">{author}</span> · <time dateTime={comment.createdAt}>{when}</time>
        {comment.edited && " · edited"}
      </p>
      {mode === "edit" ? (
        <CommentForm
          userId={userId}
          draftName={`edit:${comment.id}`}
          label="Edit your comment"
          submitLabel="Save changes"
          initial={comment.content}
          autoFocus
          onCancel={close}
          onSubmit={async (content) => {
            await editComment(comment.id, content);
            close();
            onChanged();
          }}
        />
      ) : (
        // Rendered as text (never as HTML): comments are written by other users.
        <p className="whitespace-pre-line break-words text-gray-900">{comment.content}</p>
      )}
      {mode !== "edit" && (
        <div className="flex flex-wrap gap-1">
          {onReply && <Button size="sm" variant="ghost" onClick={onReply} aria-label={`Reply to ${context}`}>Reply</Button>}
          {own && <Button size="sm" variant="ghost" onClick={() => setMode("edit")} aria-label={`Edit ${context}`}>Edit</Button>}
          {(own || moderator) && <Button size="sm" variant="ghost" onClick={() => setMode("delete")} aria-label={`Delete ${context}`}>Delete</Button>}
          {!own && <Button size="sm" variant="ghost" onClick={() => setMode("report")} aria-label={`Report ${context}`}>Report</Button>}
        </div>
      )}

      <ConfirmDialog open={mode === "delete"} danger title="Delete this comment?" confirmLabel="Delete comment" onConfirm={remove} onCancel={close}>
        {comment.parentId === null && comment.replies.length > 0
          ? "The comment and all of its replies will be removed. This cannot be undone."
          : "The comment will be removed. This cannot be undone."}
      </ConfirmDialog>
      <ConfirmDialog open={mode === "report"} title="Report this comment?" confirmLabel="Send report" noteLabel="Reason (required)" errorMessage={dialogError} onConfirm={report} onCancel={close}>
        An administrator will review the comment. The author is not told who reported it.
      </ConfirmDialog>
    </article>
  );
};

export default CommentItem;
