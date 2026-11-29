import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";

function UserMgr() {
  const [users, setUsers] = useState<unknown>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    const fetchUsers = async () => {
      try {
        const response = await apiFetch("/admin/users");

        if (!response.ok) {
          throw new Error(`HTTP ${response.status}: ${response.statusText}`);
        }

        const data = await response.json();
        setUsers(data);
      } catch (err) {
        setError(err instanceof Error ? err.message : "Unknown error");
      }
    };

    fetchUsers();
  }, []);

  return (
    <div>
      <div className="space-y-6">
          <p className="text-sm text-muted-foreground">Admin &gt; Users</p>
          <div>
              <h1 className="text-3xl font-bold">Users</h1>
              <p className="text-muted-foreground mt-1">
              Find an account and lock or unlock access to the platform.
              </p>
          </div>
      </div>

      {error && <p className="text-red-600">{error}</p>}

      {users !== null && (
        <pre className="overflow-auto rounded-lg bg-gray-100 p-4 text-sm">
          {JSON.stringify(users, null, 2)}
        </pre>
      )}

      {users === null && !error && <p>Loading users...</p>}
    </div>
  );
}

export default UserMgr;