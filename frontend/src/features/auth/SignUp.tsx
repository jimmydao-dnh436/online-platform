import AuthCard from "../../components/AuthCard"
import { useState } from "react";


const SignUp = () => {
    const [username, setUsername] = useState("");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [displayName, setDisplayName] = useState("");

    const submit = async () => {
        alert("submitted");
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

                if (response.ok) {
                    console.log("Registration successful!");
                } else {
                    const text = await response.text();
                    console.log("Registration failed:", response.status, text);
                    console.log("Registration failed!");
                }

            } catch (error) {
                console.error("Could not connect to the backend:", error);
            }
    };
    return (
        <div className="min-h-screen w-full bg-background flex justify-center">
            <div className="mx-auto mt-40 w-full max-w-md">
                <AuthCard title="Create New Account!">
                    <form className="mt-6 flex flex-col gap-4" onSubmit={(e)=>{e.preventDefault(); submit();}}>
                        <label htmlFor="username" className="font-bold">Username</label>
                        <input id="username" type="text" placeholder="JohnDoe2006" className="border rounded-lg p-3" value={username} onChange={(e) => setUsername(e.target.value)}/>
                        <label htmlFor="displayname" className="font-bold">Display name</label>
                        <input id="displayname" type="text" placeholder="John Doe" className="border rounded-lg p-3" value={displayName} onChange={(e) => setDisplayName(e.target.value)}/>
                        <label htmlFor="email" className="font-bold">Email</label>
                        <input id="email" type="email" placeholder="JohnDoeHacker@gmail.com" className="border rounded-lg p-3" value={email} onChange={(e) => setEmail(e.target.value)}/>
                        <label htmlFor="password" className="font-bold">Password</label>
                        <input id="password" type="password" placeholder="Sample123*" className="border rounded-lg p-3" value={password} onChange={(e) => setPassword(e.target.value)}/>
                        <button type="submit" className="bg-blue-600 text-white rounded-lg p-3 mt-3">Sign Up</button>
                    </form>
                </AuthCard>
            </div>
        </div>
    );
};

export default SignUp;