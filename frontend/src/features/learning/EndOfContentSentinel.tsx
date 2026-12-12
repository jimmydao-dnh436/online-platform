import { useEffect, useRef } from "react";

interface EndOfContentSentinelProps {
  /** Called once, the first time the end of the content scrolls into view. */
  onReached: () => void;
}

// An empty marker placed after the last line of a text or document body. Reading to the end is the
// only "I read it" signal a page of text can give, and it maps to the server's rule that a
// document counts as read at 90 % (BR-LRN-02). Not used for video: its position is the player's.
const EndOfContentSentinel = ({ onReached }: EndOfContentSentinelProps) => {
  const marker = useRef<HTMLDivElement>(null);
  const callback = useRef(onReached);

  useEffect(() => {
    callback.current = onReached;
  });

  useEffect(() => {
    const element = marker.current;
    if (!element || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        observer.disconnect(); // report once per opened lesson
        callback.current();
      }
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, []);

  return <div ref={marker} aria-hidden="true" className="h-px" />;
};

export default EndOfContentSentinel;
