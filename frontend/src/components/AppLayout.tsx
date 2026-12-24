import { Outlet, useLocation } from "react-router-dom";
import { MAIN_ID } from "../mainId";
import Footer from "./Footer";
import Navbar from "./Navbar";
import SkipLink from "./SkipLink";
import ConnectivityBanner from "./ConnectivityBanner";
import PreferencesLoader from "./PreferencesLoader";

// Shared chrome (Navbar + Footer) for every page except login/register.
// Pages render only their own content inside <main>; they must not add Navbar/Footer again.
// <main> is focusable by script (tabIndex -1) so AppRoot can move focus there after navigation.
const AppLayout = () => {
  const location = useLocation();
  // Pages that open with a full-width band (home, one course) sit directly under the navbar.
  const fullBleed = location.pathname === "/" || /^\/courses\/[^/]+$/.test(location.pathname);
  return (
  <>
    <SkipLink />
    <Navbar />
    <ConnectivityBanner />
    <PreferencesLoader />
    <main
      id={MAIN_ID}
      tabIndex={-1}
      className={`bg-background min-h-screen pb-12 focus:outline-none ${fullBleed ? "pt-0" : "pt-6"}`}
    >
      <Outlet />
    </main>
    <Footer />
  </>
  );
};

export default AppLayout;
