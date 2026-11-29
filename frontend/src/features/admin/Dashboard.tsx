import {
  Users,
  BookOpen,
  GraduationCap,
  Flag,
} from "lucide-react";

const Dashboard = () => {
    {/*Mock/Dummy Data*/}
  const stats = [
    {
      label: "Total Users",
      value: "1,250",
      icon: Users,
    },
    {
      label: "Total Courses",
      value: "86",
      icon: BookOpen,
    },
    {
      label: "Enrollments",
      value: "3,420",
      icon: GraduationCap,
    },
    {
      label: "Pending Reports",
      value: "12",
      icon: Flag,
    },
  ];

  return (
    <div className="space-y-6">
      <p className="text-sm text-muted-foreground">Admin &gt; Dashboard</p>
      <div>
        <h1 className="text-3xl font-bold">Dashboard</h1>
        <p className="text-muted-foreground mt-1">
          Overview of your learning platform.
        </p>
      </div>
      <div className="grid grid-cols-2 xl:grid-cols-4 gap-4">
        {stats.map(({ label, value, icon: Icon }) => (
          <div
            key={label}
            className="bg-white border border-gray-200 rounded-xl p-5"
          >
            <div className="flex items-center justify-between">
              <p className="text-sm text-muted-foreground">
                {label}
              </p>

              <Icon size={20} className="text-muted-foreground" />
            </div>

            <p className="text-2xl font-bold mt-3">
              {value}
            </p>
          </div>
        ))}
      </div>

      <div className="bg-white border border-gray-200 rounded-xl p-5">
        <h2 className="font-semibold text-lg">
          Recent Activities
        </h2>

        <p className="text-sm text-muted-foreground mt-2">
          Recent platform activities will appear here.
        </p>
      </div>

    </div>
  );
};

export default Dashboard;