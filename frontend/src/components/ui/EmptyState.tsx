import type { ReactNode } from "react";

interface EmptyStateProps {
  title: string;
  description?: string;
  /** Optional call to action, e.g. a Link or Button. */
  action?: ReactNode;
}

const EmptyState = ({ title, description, action }: EmptyStateProps) => (
  <div className="rounded-xl border border-dashed border-gray-300 bg-white p-10 text-center">
    <h2 className="text-lg font-semibold text-gray-900">{title}</h2>
    {description && <p className="mt-1 text-gray-600">{description}</p>}
    {action && <div className="mt-4 flex justify-center">{action}</div>}
  </div>
);

export default EmptyState;
