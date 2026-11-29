import AuthCard from "../../components/AuthCard";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../Context";

const SignIn = () => {
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const { login } = useAuth();
  const navigate = useNavigate();

  const submit = async () => {
    setError("");

    try {
      const profile = await login(identifier, password);

      navigate(
        profile.platformRole === "ADMIN" ? "/admin" : "/user"
      );

      console.log("Login successful!");
    } catch (error) {
      setError(
        error instanceof Error
          ? error.message
          : "Login failed."
      );
    }
  };
  return (
    <div className="min-h-screen w-full bg-background flex justify-center">
      <div className="mx-auto mt-40 w-full max-w-md">
        <AuthCard title="Welcome Back! 👋">
          <form className="mt-6 flex flex-col gap-4" onSubmit={(e) => {e.preventDefault();submit();}}>
            <label htmlFor="identifier" className="font-bold">Username/Email</label>
            <input id="identifier" type="text" placeholder="JohnDoe2006" className="border rounded-lg p-3" value={identifier} onChange={(e) => setIdentifier(e.target.value)}/>
            <label htmlFor="password" className="font-bold">Password</label>
            <input id="password" type="password" placeholder="Sample123*" className="border rounded-lg p-3" value={password} onChange={(e) => setPassword(e.target.value)}/>

            {error && (<p className="text-red-500 text-sm">{error}</p>)}
            <button className="bg-blue-600 text-white rounded-lg p-3 mt-3">Sign In</button>


          </form>
        </AuthCard>
      </div>
    </div>

  );
};

export default SignIn;