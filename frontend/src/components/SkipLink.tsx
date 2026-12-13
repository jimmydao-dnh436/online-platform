import { MAIN_ID } from "../mainId";

// First focusable element of the page: lets keyboard users jump over the Navbar. Hidden until it
// receives focus. It moves focus itself instead of using href="#main-content", because a hash
// link would change the URL and add a history entry in this router.
const SkipLink = () => (
  <a
    href={`#${MAIN_ID}`}
    onClick={(event) => {
      event.preventDefault();
      document.getElementById(MAIN_ID)?.focus();
    }}
    className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-lg focus:bg-blue-700 focus:px-4 focus:py-2 focus:text-white focus:outline-none focus:ring-2 focus:ring-blue-300"
  >
    Skip to content
  </a>
);

export default SkipLink;
