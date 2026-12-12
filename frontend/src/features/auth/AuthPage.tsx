import type { ReactNode } from "react";
import AuthCard from "../../components/AuthCard";
import { MAIN_ID } from "../../mainId";

// Full-screen shell shared by the auth pages that have no Navbar (forgot/reset password). Login and
// Register keep their own copy of this markup so their layout stays untouched.
const AuthPage = ({ title, description, children }: {
  title: string;
  description?: string;
  children: ReactNode;
}) => (
  <main id={MAIN_ID} tabIndex={-1} className="min-h-screen w-full bg-background flex justify-center px-4 focus:outline-none">
    <div className="mx-auto mt-16 w-full max-w-md pb-10 sm:mt-40">
      <AuthCard title={title} description={description}>
        {children}
      </AuthCard>
    </div>
  </main>
);

export default AuthPage;
