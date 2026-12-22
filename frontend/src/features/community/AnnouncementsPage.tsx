import { useParams } from "react-router-dom";
import { useOnline } from "../../hooks/useOnline";
import { useAuth } from "../../useAuth";
import AnnouncementList from "./AnnouncementList";
import CourseBackLink from "./CourseBackLink";
import NeedsConnection from "./NeedsConnection";

const AnnouncementsPage = () => {
  const { courseId = "" } = useParams();
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      <CourseBackLink courseId={courseId} />
      <h1 className="mt-2 text-3xl font-bold text-gray-900">Announcements</h1>
      <div className="mt-6">
        {!online || isOfflineSession ? (
          <NeedsConnection what="Announcements" />
        ) : (
          <AnnouncementList key={`${user?.id}:${courseId}`} courseId={courseId} emptyText="Messages from your instructor appear here." />
        )}
      </div>
    </div>
  );
};

export default AnnouncementsPage;
