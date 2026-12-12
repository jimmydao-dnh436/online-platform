import { Outlet } from "react-router-dom";
import { MAIN_ID } from "../mainId";
import Footer from "./Footer";
import Navbar from "./Navbar";
import SkipLink from "./SkipLink";

// Shared chrome (Navbar + Footer) for every page except login/register.
// Pages render only their own content inside <main>; they must not add Navbar/Footer again.
// <main> is focusable by script (tabIndex -1) so AppRoot can move focus there after navigation.
const AppLayout = () => (
  <>
    <SkipLink />
    <Navbar />
    <main
      id={MAIN_ID}
      tabIndex={-1}
      className="bg-background min-h-screen pt-6 pb-12 focus:outline-none"
    >
      <Outlet />
    </main>
    <Footer />
  </>
);

export default AppLayout;
