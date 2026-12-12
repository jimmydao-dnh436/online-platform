import { Outlet } from "react-router-dom";
import Navbar from "../../components/Navbar";
import AdminConsole from "./components/AdminConsole";
import Footer from "../../components/Footer";

const AdminHome = () => {
  return (
    <>
      <Navbar />
      <main className="bg-background min-h-screen pt-6">
        <div className="mx-20 flex items-start gap-8">
          <AdminConsole />
          <section className="flex-1 min-w-0">
            <Outlet />
          </section>
        </div>
      </main>
      <Footer/>
    </>
  );
};

export default AdminHome;