import { useState } from "react";

interface CopyableIdProps {
  id: string;
  /** What the id identifies, used in the button name: "Copy account ID". */
  label: string;
  /** Show the whole value (the person has to read or send it); otherwise only its first 8 characters. */
  full?: boolean;
}

/** An internal id is never something to read: show a short form and let the person copy the whole value. */
const CopyableId = ({ id, label, full = false }: CopyableIdProps) => {
  const [state, setState] = useState<"idle" | "copied" | "failed">("idle");

  const copy = () => {
    // Without a secure context there is no clipboard: the whole value is shown so it can be selected by hand.
    void Promise.resolve()
      .then(() => navigator.clipboard.writeText(id))
      .then(() => setState("copied"), () => setState("failed"));
  };

  return (
    <span className="inline-flex max-w-full flex-wrap items-center gap-2">
      <code className="break-all text-xs">{full || state === "failed" ? id : `${id.slice(0, 8)}…`}</code>
      <button type="button" className="rounded text-xs font-semibold text-blue-800 underline" aria-label={`Copy ${label}`} onClick={copy}>
        Copy
      </button>
      <span role="status" className="text-xs">
        {state === "copied" ? "Copied" : state === "failed" ? "Select the text to copy it." : ""}
      </span>
    </span>
  );
};

export default CopyableId;
