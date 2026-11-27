import { useEffect, useState } from "react";

function Users() {
  const [users, setUsers] = useState<unknown>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    const fetchUsers = async () => {
      try {
        const response = await fetch(
          "http://localhost:8080/api/v1/admin/users?page=0&size=50",
          {
            method: "GET",
            headers: {
              "Accept": "application/json"
            },
            credentials: "include"
          }
        );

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
    <div className="p-6">
      <h1 className="text-xl font-bold mb-4">Registered Users</h1>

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

export default Users;