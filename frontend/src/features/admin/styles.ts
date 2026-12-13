// Shared class names so every filter field and table looks and focuses the same way.
// Kept out of AdminParts.tsx because react-refresh wants component files to export components only.
// Colours are explicit Tailwind palette values: the theme defines no `primary` or `muted` tokens.
export const FIELD_CLASS =
  "rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";
export const TH_CLASS =
  "px-4 py-3 text-left text-xs font-semibold uppercase tracking-wide text-gray-700";
export const TD_CLASS = "px-4 py-3 text-sm text-gray-900 align-top";
