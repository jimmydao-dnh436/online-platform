import { safeHttpUrl } from "../../lib/safeUrl";

interface ThumbnailProps {
  url: string | null | undefined;
  /** Describes the course for screen readers; the card title usually repeats it, so keep it short. */
  alt: string;
  className?: string;
  /** Text used to pick the placeholder colour and its big letter (usually the course title). */
  seed?: string;
}

// Six calm gradients. The same seed always maps to the same one, so a course keeps its colour between visits.
const PLACEHOLDERS = [
  "from-blue-600 to-indigo-700",
  "from-teal-500 to-cyan-700",
  "from-violet-500 to-purple-700",
  "from-emerald-500 to-teal-700",
  "from-sky-500 to-blue-700",
  "from-slate-600 to-slate-800",
];

/** Small deterministic string hash; only used to choose a placeholder, never for anything security related. */
const pickPlaceholder = (seed: string): string => {
  let hash = 0;
  for (const char of seed) hash = (hash * 31 + char.codePointAt(0)!) >>> 0;
  return PLACEHOLDERS[hash % PLACEHOLDERS.length];
};

// An <img> is rendered only for http(s) URLs; anything else gets a coloured placeholder with the title's first letter.
const Thumbnail = ({ url, alt, className = "", seed = "" }: ThumbnailProps) => {
  const src = safeHttpUrl(url);
  if (!src) {
    // Skip a leading "[Demo]" style tag so the letter comes from the real title.
    const letter = seed.replace(/^\[[^\]]*\]\s*/, "").trim().charAt(0).toUpperCase();
    return (
      <div
        // An empty alt marks the picture as decorative, so the placeholder is hidden from readers too.
        role={alt ? "img" : undefined}
        aria-label={alt || undefined}
        aria-hidden={alt ? undefined : true}
        className={`flex items-center justify-center bg-gradient-to-br ${pickPlaceholder(seed)} ${className}`}
      >
        {letter && <span aria-hidden="true" className="select-none text-5xl font-bold text-white/80">{letter}</span>}
      </div>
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
