import { Outlet } from "react-router-dom";
import AdminConsole from "./components/AdminConsole";

// Admin shell: side menu + page area. Navbar, Footer and <main> come from AppLayout.
// Stacked on small screens (margins shrink too) so nothing forces horizontal page scroll at 375px;
// `min-w-0` lets wide tables scroll inside their own container instead of stretching the page.
const AdminHome = () => {
  return (
    <div className="mx-4 flex flex-col items-stretch gap-6 lg:mx-20 lg:flex-row lg:items-start lg:gap-8">
      <AdminConsole />
      <section className="min-w-0 flex-1">
        <Outlet />
      </section>
    </div>
  );
};

export default AdminHome;
