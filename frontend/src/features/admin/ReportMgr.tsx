import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";
import type { PageResponse, ContentReportView } from "../../services/interfaces";

const ReportMgr = () => {
    const [reports, setReports] = useState();
    useEffect(()  => {
        const fetchReports = async () => {
            const response = await apiFetch("/admin/reports");
            const data : PageResponse<ContentReportView> = await response.json();

            console.log(data.content);
        }

        fetchReports();
    }, [])

    return (
        <div className="space-y-6">
            <p className="text-sm text-muted-foreground"> Admin &gt; Reports </p>
            <div>
                <h1 className="text-3xl font-bold">Content reports</h1>
                <p className="text-muted-foreground mt-1">
                Review comments that learners reported and decide what to do with them.
                </p>
            </div>
        </div>
    );
}

export default ReportMgr