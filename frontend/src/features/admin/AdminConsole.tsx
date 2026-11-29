import { NavLink } from "react-router-dom";
import {
  LayoutDashboard,
  Users,
  BookOpen,
  Flag,
  History,
} from "lucide-react";

const items = [
  { label: "Dashboard", path: "/admin", icon: LayoutDashboard, end: true },
  { label: "Users", path: "/admin/users", icon: Users },
  { label: "Courses", path: "/admin/courses", icon: BookOpen },
  { label: "Reports", path: "/admin/reports", icon: Flag },
  { label: "Audit Log", path: "/admin/audit-log", icon: History },
];

const AdminConsole = () => {
  return (
    <aside className="w-60 h-74.5 shrink-0 bg-white border border-gray-200 rounded-xl p-4">
      <h2 className="text-lg font-semibold mb-4">
        ADMIN CONSOLE
      </h2>

      <nav>
        <ul className="flex flex-col gap-2">
          {items.map(({ label, path, icon: Icon, end }) => (
            <li key={path}>
              <NavLink
                to={path} end={end}
                className={({ isActive }) =>
                  `flex items-center gap-3 p-2 rounded-lg transition-colors ${
                    isActive ? "bg-primary" : "text-foreground hover:bg-gray-100"}`
                }
              >
                <Icon size={20} />
                <span>{label}</span>
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </aside>
  );
};

export default AdminConsole;