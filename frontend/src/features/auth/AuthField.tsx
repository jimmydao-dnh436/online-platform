import type { InputHTMLAttributes } from "react";

interface AuthFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "id" | "className"> {
  id: string;
  label: string;
  /** Message for this field; when set the input is marked invalid and linked to the message. */
  error?: string;
  /** Short hint shown under the field (linked with aria-describedby too). */
  hint?: string;
}

const INPUT_CLASS =
  "border rounded-lg p-3 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

// Label + input + error, shared by every auth form so the accessibility wiring is written once:
// `aria-invalid` flags the field and `aria-describedby` makes a screen reader read the message
// together with the field name.
//
// A form-level message (for example "wrong username or password") lives outside any one field; the
// caller passes `aria-invalid` and `aria-describedby` for it and they are merged with the field's own.
const AuthField = ({
  id,
  label,
  error,
  hint,
  "aria-invalid": ariaInvalid,
  "aria-describedby": extraDescribedBy,
  ...input
}: AuthFieldProps) => {
  const errorId = `${id}-error`;
  const hintId = `${id}-hint`;
  const describedBy = [error ? errorId : null, hint ? hintId : null, extraDescribedBy]
    .filter(Boolean)
    .join(" ");

  return (
    <>
      <label htmlFor={id} className="font-bold">{label}</label>
      <input
        {...input}
        id={id}
        className={INPUT_CLASS}
        aria-invalid={error ? true : ariaInvalid}
        aria-describedby={describedBy || undefined}
      />
      {hint && <p id={hintId} className="-mt-2 text-sm text-gray-600">{hint}</p>}
      {error && (
        <p id={errorId} role="alert" className="text-red-600 text-sm">{error}</p>
      )}
    </>
  );
};

export default AuthField;
