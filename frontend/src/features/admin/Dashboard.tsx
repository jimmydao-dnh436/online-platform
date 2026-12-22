import { Activity, BookCheck, GraduationCap, Percent, UserPlus } from "lucide-react";
import EmptyState from "../../components/ui/EmptyState";
import Spinner from "../../components/ui/Spinner";
import { getDashboard } from "../../services/adminService";
import { useAsync } from "../../hooks/useAsync";
import { AdminError, PageHeader, StatusBadge, TableScroll } from "./AdminParts";
import { formatDateTime, formatRate } from "./format";
import { TD_CLASS, TH_CLASS } from "./styles";

const numberFormat = new Intl.NumberFormat();

// The backend exposes enrolment and completion figures only. It has no total user, total course or
// pending report count, so none is shown here rather than inventing one.
const Dashboard = () => {
  const { data, error, loading, reload } = useAsync(
    (signal) => getDashboard(signal),
    [],
  );

  if (error !== undefined) {
    return (
      <div className="space-y-6">
        <PageHeader title="Dashboard" description="Enrolment and completion figures." />
        <AdminError error={error} onRetry={reload} />
      </div>
    );
  }

  if (loading || !data) {
    return (
      <div className="space-y-6">
        <PageHeader title="Dashboard" description="Enrolment and completion figures." />
        <Spinner label="Loading dashboard" />
      </div>
    );
  }

  const { figures, courses } = data;
  const cards = [
    { label: "Total enrolments", value: numberFormat.format(figures.totalEnrolments), icon: GraduationCap },
    { label: "New enrolments (30 days)", value: numberFormat.format(figures.newEnrolmentsLast30Days), icon: UserPlus },
    { label: "Completions (30 days)", value: numberFormat.format(figures.completionsLast30Days), icon: BookCheck },
    { label: "Active learners (7 days)", value: numberFormat.format(figures.activeLearnersLast7Days), icon: Activity },
    { label: "Average completion rate", value: formatRate(figures.averageCompletionRate), icon: Percent },
  ];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Dashboard"
        description={`Enrolment and completion figures. Updated ${formatDateTime(data.generatedAt)}.`}
      />

      <ul className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {cards.map(({ label, value, icon: Icon }) => (
          <li key={label} className="rounded-xl border border-gray-200 bg-white p-5">
            <div className="flex items-center justify-between">
              <p className="text-sm text-gray-700">{label}</p>
              <Icon size={20} className="text-gray-600" aria-hidden="true" />
            </div>
            <p className="mt-3 text-2xl font-bold text-gray-900">{value}</p>
          </li>
        ))}
      </ul>

      <section aria-labelledby="dashboard-courses">
        <h2 id="dashboard-courses" className="mb-3 text-lg font-semibold text-gray-900">
          Courses with enrolments
        </h2>
        {courses.length === 0 ? (
          <EmptyState
            title="No enrolments yet"
            description="Courses appear here once at least one learner has enrolled."
          />
        ) : (
          <TableScroll label="Courses with enrolments">
            <table className="min-w-full divide-y divide-gray-200">
              <caption className="sr-only">Enrolment figures for each course</caption>
              <thead className="bg-gray-50">
                <tr>
                  <th scope="col" className={TH_CLASS}>Course</th>
                  <th scope="col" className={TH_CLASS}>Status</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>Enrolments</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>In progress</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>Completed</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>Left course</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>Completion</th>
                  <th scope="col" className={`${TH_CLASS} text-right`}>Avg. progress</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {courses.map((course) => (
                  <tr key={course.courseId}>
                    <th scope="row" className={`${TD_CLASS} text-left font-medium`}>{course.title}</th>
                    <td className={TD_CLASS}><StatusBadge status={course.status} /></td>
                    <td className={`${TD_CLASS} text-right`}>{numberFormat.format(course.enrolments)}</td>
                    <td className={`${TD_CLASS} text-right`}>{numberFormat.format(course.active)}</td>
                    <td className={`${TD_CLASS} text-right`}>{numberFormat.format(course.completed)}</td>
                    <td className={`${TD_CLASS} text-right`}>{numberFormat.format(course.dropped)}</td>
                    <td className={`${TD_CLASS} text-right`}>{formatRate(course.completionRate)}</td>
                    <td className={`${TD_CLASS} text-right`}>{course.averageProgressPercent}%</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        )}
      </section>
    </div>
  );
};

export default Dashboard;
