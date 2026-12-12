import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router-dom'
import './index.css'
import router from './router.tsx'
import { AuthProvider } from './Context.tsx'
import ErrorBoundary from './components/ui/ErrorBoundary.tsx'
import { ToastProvider } from './components/ui/Toast.tsx'

// Providers wrap the router so every page can use auth state and toasts; the boundary is the
// last line of defence for errors thrown outside a route's own errorElement.
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ErrorBoundary>
      <AuthProvider>
        <ToastProvider>
          <RouterProvider router={router} />
        </ToastProvider>
      </AuthProvider>
    </ErrorBoundary>
  </StrictMode>,
)

if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => { void navigator.serviceWorker.register('/sw.js') })
}
