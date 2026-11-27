import AuthCard from "../../components/AuthCard";

const SignIn = () => {
  return (
    <div className="min-h-screen w-full bg-background flex justify-center">
      <div className="mx-auto mt-40 w-full max-w-md">
        <AuthCard title="Welcome Back! 👋">
          <form className="mt-6 flex flex-col gap-4">
            <label htmlFor="username" className="font-bold">Username</label>
            <input id="username" type="text" placeholder="JohnDoe2006" className="border rounded-lg p-3"/>
            <label htmlFor="password" className="font-bold">Password</label>
            <input id="password" type="password" placeholder="Sample123*" className="border rounded-lg p-3"/>
            <button className="bg-blue-600 text-white rounded-lg p-3 mt-3">Sign In</button>
          </form>
        </AuthCard>
      </div>
    </div>

  );
};

export default SignIn;