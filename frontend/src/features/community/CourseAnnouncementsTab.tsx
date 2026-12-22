import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { useToast } from "../../components/ui/useToast";
import { useDraft } from "../../hooks/useDraft";
import { useOnline } from "../../hooks/useOnline";
import { ANNOUNCEMENT_MAX_LENGTH, ANNOUNCEMENT_TITLE_MAX_LENGTH, publishAnnouncement } from "../../services/communityService";
import { useAuth } from "../../useAuth";
import AnnouncementList from "./AnnouncementList";
import NeedsConnection from "./NeedsConnection";

const INPUT = "mt-1 block w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-base text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

const Editor = ({ courseId, userId, hidden }: { courseId: string; userId: string; hidden: boolean }) => {
  const toast = useToast();
  const [title, setTitle, clearTitle] = useDraft(userId, `announcement-title:${courseId}`);
  const [content, setContent, clearContent] = useDraft(userId, `announcement-body:${courseId}`);
  const [confirming, setConfirming] = useState(false);
  const [version, setVersion] = useState(0);
  const ready = title.trim() !== "" && content.trim() !== "";

  const ask = (event: FormEvent) => {
    event.preventDefault();
    if (ready) setConfirming(true);
  };

  // A refusal stays in the dialog; the typed text is only cleared once the server accepted it.
  const publish = async () => {
    await publishAnnouncement(courseId, { title: title.trim(), content: content.trim() });
    clearTitle();
    clearContent();
    setConfirming(false);
    setVersion((current) => current + 1);
    toast.show("Announcement posted.", "success");
  };

  return (
    <div className="space-y-8">
      {hidden ? (
        <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950">
          This course is hidden. You can post announcements again once it is visible.
        </p>
      ) : (
        <form onSubmit={ask} className="space-y-3 rounded-xl border border-gray-200 bg-white p-5">
          <h2 className="text-lg font-semibold">New announcement</h2>
          <label className="block text-sm font-medium text-gray-800">
            Title
            <input className={INPUT} value={title} maxLength={ANNOUNCEMENT_TITLE_MAX_LENGTH} onChange={(event) => setTitle(event.target.value)} />
          </label>
          <label className="block text-sm font-medium text-gray-800">
            Message
            <textarea className={INPUT} rows={6} value={content} maxLength={ANNOUNCEMENT_MAX_LENGTH} onChange={(event) => setContent(event.target.value)} />
          </label>
          <p className="text-sm text-gray-600">Enrolled learners are notified. A posted announcement cannot be edited or deleted.</p>
          <Button type="submit" disabled={!ready}>Post announcement</Button>
        </form>
      )}

      <section aria-labelledby="past-announcements" className="space-y-3">
        <h2 id="past-announcements" className="text-lg font-semibold">Posted announcements</h2>
        <AnnouncementList courseId={courseId} version={version} emptyText="What you post appears here." />
      </section>

      <ConfirmDialog open={confirming} title="Post this announcement?" confirmLabel="Post to learners" onConfirm={publish} onCancel={() => setConfirming(false)}>
        “{title.trim()}” will be sent to the learners of this course. It cannot be edited or deleted afterwards.
      </ConfirmDialog>
    </div>
  );
};

/** Owner-only tab of the course editor. */
const CourseAnnouncementsTab = ({ courseId, hidden }: { courseId: string; hidden: boolean }) => {
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  if (!user) return null;
  if (!online || isOfflineSession) return <NeedsConnection what="Announcements" />;
  return <Editor key={`${user.id}:${courseId}`} courseId={courseId} userId={user.id} hidden={hidden} />;
};

export default CourseAnnouncementsTab;
