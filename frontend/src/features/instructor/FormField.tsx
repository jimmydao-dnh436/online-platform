import type { ReactNode } from "react";

interface FormFieldProps {
  id: string;
  label: string;
  /** Server or client validation message for this field. */
  error?: string;
  hint?: string;
  required?: boolean;
  children: ReactNode;
}

// Wraps one control with its label, hint and error. The control must use the same `id` and should
// set aria-describedby to `${id}-msg` (see `describedBy`) so screen readers read the hint/error.
const FormField = ({ id, label, error, hint, required, children }: FormFieldProps) => (
  <div>
    <label htmlFor={id} className="block text-sm font-medium text-gray-800">
      {label}
      {required && <span aria-hidden="true"> *</span>}
    </label>
    {children}
    <p
      id={`${id}-msg`}
      className={`mt-1 text-sm ${error ? "text-red-700" : "text-gray-600"}`}
      role={error ? "alert" : undefined}
    >
      {error ?? hint}
    </p>
  </div>
);

export default FormField;
