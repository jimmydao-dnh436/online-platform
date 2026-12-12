import { useState, useEffect } from "react";
import { apiFetch } from "../../services/api";

const AuditLog = () => {
    return (
        <div className="space-y-6">
            <p className="text-sm text-muted-foreground">Admin &gt; Audit log</p>
            <div>
                <h1 className="text-3xl font-bold">Audit log</h1>
                <p className="text-muted-foreground mt-1">
                Every admin action, newest first. Entries can't be edited or deleted.
                </p>
            </div>
        </div>
    );
}

export default AuditLog