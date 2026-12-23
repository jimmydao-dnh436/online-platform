import { useParams } from "react-router-dom";
import { useOnline } from "../../hooks/useOnline";
import { useAuth } from "../../useAuth";
import AnnouncementList from "./AnnouncementList";
import CourseBackLink from "./CourseBackLink";
import NeedsConnection from "./NeedsConnection";
import { useCourseHeading } from "./useCourseHeading";

const AnnouncementsPage = () => {
  const { courseId = "" } = useParams();
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  const heading = useCourseHeading(courseId);
  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      <CourseBackLink courseId={courseId} />
      {heading && <p className="mt-4 break-words text-sm font-semibold text-blue-800">{heading.courseTitle}</p>}
      <h1 className="mt-1 text-3xl font-bold text-gray-900">Announcements</h1>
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
