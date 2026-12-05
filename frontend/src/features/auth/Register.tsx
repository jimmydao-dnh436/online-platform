import AuthCard from "../../components/AuthCard"
import { useState } from "react";
import { NavLink } from "react-router-dom";


const Register = () => {
    const [username, setUsername] = useState("");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [displayName, setDisplayName] = useState("");
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [successMessage, setSuccessMessage] = useState("");

    const submit = async () => {
        setSuccessMessage("")
        setErrors({});
        const formData = {
            username,
            email,
            password,
            displayName
        };
        try {
            const response = await fetch(
                "http://localhost:8080/api/v1/auth/register",
                {
                    method: "POST",
                    headers: {
                        "Content-Type": "application/json"
                    },
                    body: JSON.stringify(formData)
                }
            );

            const data = await response.json();
            if (response.ok) {
                setErrors({});
                setSuccessMessage("Registration successful!");
            } else {
                setSuccessMessage("");
                setErrors(data.errors ?? {
                    server: data.detail || "Registration failed."
                });
            }

        } catch (error) {
            console.error("Could not connect to the backend:", error);
        }
    };
    return (
        <main className="min-h-screen w-full bg-background flex justify-center">
            <div className="mx-auto mt-40 w-full max-w-md">
                <AuthCard title="Create New Account!">
                    <form className="mt-6 flex flex-col gap-4" onSubmit={(e)=>{e.preventDefault(); submit();}}>
                        <label htmlFor="username" className="font-bold">Username</label>
                        <input id="username" type="text" placeholder="JohnDoe2006" className="border rounded-lg p-3" value={username} onChange={(e) => setUsername(e.target.value)}/>
                        {errors.username && (<p role="alert" className="text-red-500 text-sm">{errors.username}</p>)}
                        <label htmlFor="displayname" className="font-bold">Display name</label>
                        <input id="displayname" type="text" placeholder="John Doe" className="border rounded-lg p-3" value={displayName} onChange={(e) => setDisplayName(e.target.value)}/>
                        {errors.displayName && (<p role="alert"className="text-red-500 text-sm">{errors.displayName}</p>)}
                        <label htmlFor="email" className="font-bold">Email</label>
                        <input id="email" type="email" placeholder="JohnDoeHacker@gmail.com" className="border rounded-lg p-3" value={email} onChange={(e) => setEmail(e.target.value)}/>
                        {errors.email && (<p role="alert"className="text-red-500 text-sm">{errors.email}</p>)}
                        <label htmlFor="password" className="font-bold">Password</label>
                        <input id="password" type="password" placeholder="Sample123*" className="border rounded-lg p-3" value={password} onChange={(e) => setPassword(e.target.value)}/>
                        {errors.password && (<p role="alert" className="text-red-500 text-sm">{errors.password}</p>)}


                        {successMessage ? (
                            <div className="flex flex-col gap-3 mt-3">
                                <p className="text-green-600 text-center">{successMessage}</p>
                                <NavLink to="/auth/login" className="bg-blue-600 text-white rounded-lg p-3 text-center cursor-pointer">
                                    Go to Log In
                                </NavLink>
                            </div>
                        ) : (
                            <button type="submit" className="bg-blue-600 text-white rounded-lg p-3 mt-3 cursor-pointer">
                                Register
                            </button>
                        )}
                    </form>
                </AuthCard>
            </div>
        </main>
    );
};

export default Register;