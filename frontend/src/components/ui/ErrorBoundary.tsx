import { Component, type ErrorInfo, type ReactNode } from "react";

interface ErrorBoundaryProps {
  children: ReactNode;
  /** Custom fallback; the default is a short message with a reload button. */
  fallback?: ReactNode;
}

interface ErrorBoundaryState {
  failed: boolean;
}

// Error boundaries must be class components in React; this is the only class in the app.
// It works like recover() in Go: a render panic in the subtree is caught here instead of
// blanking the whole page.
class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { failed: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { failed: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    // No remote logging yet; keep the stack in the console for developers.
    console.error("Unhandled UI error", error, info.componentStack);
  }

  render() {
    if (!this.state.failed) return this.props.children;
    if (this.props.fallback) return this.props.fallback;

    return (
      <div role="alert" className="mx-auto mt-24 max-w-md rounded-xl bg-white p-8 text-center shadow">
        <h1 className="text-xl font-bold">Something went wrong</h1>
        <p className="mt-2 text-gray-600">An unexpected error occurred. Reloading the page usually fixes it.</p>
        <button
          type="button"
          onClick={() => window.location.reload()}
          className="mt-4 rounded-lg bg-blue-700 px-4 py-2 text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
        >
          Reload page
        </button>
      </div>
    );
  }
}

export default ErrorBoundary;
