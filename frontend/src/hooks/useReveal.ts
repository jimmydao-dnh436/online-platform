import { useCallback, useState } from "react";

/**
 * Plays the entrance animation (`.reveal` in index.css) the first time an element scrolls into view.
 * Spread the class on the element and pass `ref` to it. Without IntersectionObserver the element is shown at
 * once; with "reduce motion" or in print the CSS never hides it.
 */
export const useReveal = () => {
  const [shown, setShown] = useState(() => typeof IntersectionObserver === "undefined");
  // React 19 runs the returned function when the element is removed.
  const ref = useCallback((node: Element | null) => {
    if (!node || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver((entries) => {
      if (!entries.some((entry) => entry.isIntersecting)) return;
      setShown(true);
      observer.disconnect();
    });
    observer.observe(node);
    return () => observer.disconnect();
  }, []);
  return { ref, className: shown ? "reveal is-visible" : "reveal" };
};
