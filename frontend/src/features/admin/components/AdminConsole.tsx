import { NavLink } from "react-router-dom";
import {
  LayoutDashboard,
  Users,
  BookOpen,
  Tags,
  Flag,
  History,
} from "lucide-react";

const items = [
  { label: "Dashboard", path: "/admin", icon: LayoutDashboard, end: true },
  { label: "Users", path: "/admin/users", icon: Users },
  { label: "Courses", path: "/admin/courses", icon: BookOpen },
  { label: "Categories", path: "/admin/categories", icon: Tags },
  { label: "Reports", path: "/admin/reports", icon: Flag },
  { label: "Audit Log", path: "/admin/audit-log", icon: History },
];

// Full-width above the content on phones, fixed-width side menu from `lg` up. Colours are explicit
// palette values because the theme defines no `primary` / `foreground` tokens.
const AdminConsole = () => {
  return (
    <aside className="w-full shrink-0 rounded-xl border border-gray-200 bg-white p-4 lg:w-60">
      <h2 className="mb-4 text-lg font-semibold text-gray-900">ADMIN CONSOLE</h2>

      <nav aria-label="Admin sections">
        <ul className="flex flex-col gap-2">
          {items.map(({ label, path, icon: Icon, end }) => (
            <li key={path}>
              <NavLink
                to={path}
                end={end}
                className={({ isActive }) =>
                  `flex items-center gap-3 rounded-lg p-2 transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
                    isActive
                      ? "bg-blue-700 text-white"
                      : "text-gray-800 hover:bg-gray-100"
                  }`
                }
              >
                <Icon size={20} aria-hidden="true" />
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
