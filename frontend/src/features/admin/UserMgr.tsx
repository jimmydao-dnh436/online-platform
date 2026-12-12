import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";
import type { ProfileResponse, PageResponse } from "../../services/interfaces";

const gridLayout =
    "grid grid-cols-[minmax(200px,1.3fr)_minmax(200px,1.5fr)_110px_110px_140px_120px] items-center gap-6 px-5";

const columns = [
    "USER",
    "EMAIL",
    "ROLE",
    "STATUS",
    "CREATED",
    "ACTION",
];

const UserMgr = () => {
    const [users, setUsers] = useState<ProfileResponse[]>([]);

    useEffect(() => {
        const fetchUsers = async () => {
            const response = await apiFetch("/admin/users");
            const data : PageResponse<ProfileResponse> = await response.json();

            setUsers(data.content);
        };

        fetchUsers();
    }, [])

    return (
        <div>
            <div className="space-y-6">
                <p className="text-sm text-muted-foreground">Admin &gt; Users</p>
                <div>
                    <h1 className="text-3xl font-bold">Users</h1>
                    <p className="text-muted-foreground mt-1"> Find an account and lock or unlock access to the platform.</p>
                </div>
            </div>

            <div className="w-full min-w-0 overflow-x-auto">
                <div className="min-w-225">

                    <div className={`${gridLayout} h-15 border-y border-slate-200 bg-slate-100`}>

                    {columns.map((column) => (
                        <div
                        key={column}
                        className="min-w-0 text-[14px] font-semibold tracking-[0.3px] text-slate-500 whitespace-nowrap"
                        >
                        {column}
                        </div>
                    ))}

                    </div>
                    <div>
                        {users.map(user => (
                            <div
                                key={user.id} className={`${gridLayout} h-15 border-b border-slate-200`}>
                                <div>{user.displayName}</div>
                                <div>{user.email}</div>
                                <div>{user.platformRole}</div>
                                <div>{user.status}</div>
                                <div>{user.createdAt}</div>
                                <div>Action</div>
                            </div>
                        ))}
                    </div>
                </div>
            </div>
        </div>

        
    );
}

export default UserMgr;