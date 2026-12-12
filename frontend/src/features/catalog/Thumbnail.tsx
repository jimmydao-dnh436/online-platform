import { safeHttpUrl } from "../../lib/safeUrl";

interface ThumbnailProps {
  url: string | null | undefined;
  /** Describes the course for screen readers; the card title usually repeats it, so keep it short. */
  alt: string;
  className?: string;
}

// An <img> is rendered only for http(s) URLs; anything else gets a neutral placeholder block.
const Thumbnail = ({ url, alt, className = "" }: ThumbnailProps) => {
  const src = safeHttpUrl(url);
  if (!src) {
    return (
      <div
        // An empty alt marks the picture as decorative, so the placeholder is hidden from readers too.
        role={alt ? "img" : undefined}
        aria-label={alt || undefined}
        aria-hidden={alt ? undefined : true}
        className={`bg-gradient-to-br from-blue-100 to-blue-200 ${className}`}
      />
    );
  }
  return (
    <img
      src={src}
      alt={alt}
      loading="lazy"
      // Third-party image hosts do not need to learn which page the learner is on.
      referrerPolicy="no-referrer"
      className={`object-cover ${className}`}
    />
  );
};

export default Thumbnail;
