# Demo script for Module 3 (Learning) and Module 6 (Administration).
# Start the server first (see demo/README.md), then run from the project root:  powershell -ExecutionPolicy Bypass -File .\demo\run-demo.ps1
# Output is saved to demo-output.txt and is the evidence for the report.
$base  = "http://localhost:8080/api/v1"
$admin = "00000000-0000-0000-0000-0000000000a1"
$an    = "00000000-0000-0000-0000-000000000001"
$binh  = "00000000-0000-0000-0000-000000000002"
$db    = "00000000-0000-000c-0000-000000000001"
$draft = "00000000-0000-000c-0000-000000000003"
$lesson1 = "00000000-0000-0001-0000-000000000001"
$lesson2 = "00000000-0000-0001-0000-000000000002"
$report1 = "00000000-0000-0005-0000-000000000001"

function Call($title, $method, $path, $user, $body = $null, $role = $null) {
    Write-Host ""
    Write-Host "### $title"
    $who = "X-User-Id: $user"
    if ($role) { $who += ", X-User-Role: $role" }
    Write-Host "$method $path  ($who)"
    $headers = @{ "X-User-Id" = $user }
    if ($role) { $headers["X-User-Role"] = $role }
    $req = @{ Uri = "$base$path"; Method = $method; Headers = $headers; ContentType = "application/json"; UseBasicParsing = $true }
    if ($body) {
        $json = $body | ConvertTo-Json -Depth 5
        $req["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
        Write-Host ("Body: " + $json)
    }
    $code = 0; $text = ""
    try {
        $r = Invoke-WebRequest @req
        $code = [int]$r.StatusCode; $text = $r.Content
    } catch {
        $resp = $_.Exception.Response
        if ($resp -eq $null) { Write-Host "No response: $($_.Exception.Message)"; return }
        $code = [int]$resp.StatusCode
        $text = (New-Object System.IO.StreamReader($resp.GetResponseStream())).ReadToEnd()
    }
    Write-Host "HTTP $code"
    if ($text) {
        try { ($text | ConvertFrom-Json) | ConvertTo-Json -Depth 8 } catch { Write-Host $text }
    }
}

Start-Transcript -Path "$PSScriptRoot\demo-output.txt" -Force | Out-Null
$now = (Get-Date).ToUniversalTime().ToString("o")

Write-Host "===== MODULE 3: LEARNING (learner An) ====="
Call "1. Enrol in a published course"            POST   "/learning/courses/$db/enrolment" $an
Call "2. Enrol again (expect ALREADY_ENROLLED)"  POST   "/learning/courses/$db/enrolment" $an
Call "3. Enrol in a draft course (expect error)" POST   "/learning/courses/$draft/enrolment" $an
Call "4. My Courses"                              GET    "/learning/my-courses" $an
Call "5. Course outline"                          GET    "/learning/courses/$db/outline" $an
Call "6. Open lesson 1"                           GET    "/learning/courses/$db/lessons/$lesson1" $an
Call "7. Save position in lesson 1"               PUT    "/learning/courses/$db/lessons/$lesson1/position" $an @{ positionSeconds = 300; recordedAt = $now }
Call "8. Mark lesson 1 completed too early (expect COMPLETION_THRESHOLD_NOT_MET)"                       POST   "/learning/courses/$db/lessons/$lesson1/complete" $an @{ recordedAt = $now }
Call "8b. Save position at 95% of the video (completes the lesson automatically)" PUT "/learning/courses/$db/lessons/$lesson1/position" $an @{ positionSeconds = 570; recordedAt = (Get-Date).ToUniversalTime().ToString("o") }
Call "9. Progress"                                GET    "/learning/courses/$db/progress" $an
Call "10. Resume"                                 GET    "/learning/courses/$db/resume" $an

Write-Host "===== MODULE 3: OFFLINE SYNC ====="
$op1 = [guid]::NewGuid().ToString(); $op2 = [guid]::NewGuid().ToString()
$sync = @{ operations = @(
    @{ operationId = $op1; type = "SAVE_POSITION";  courseId = $db; lessonId = $lesson2; positionPercent = 40; recordedAt = $now },
    @{ operationId = $op2; type = "COMPLETE_LESSON"; courseId = $db; lessonId = $lesson2; recordedAt = $now } ) }
Call "11. Sync a queue of 2 offline operations"       POST "/learning/sync" $an $sync
Call "12. Send the same queue again (expect DUPLICATE)" POST "/learning/sync" $an $sync

Write-Host "===== MODULE 3: INSTRUCTOR VIEW ====="
Call "13. Instructor lists learners' progress"  GET "/learning/courses/$db/learners" "00000000-0000-0000-0000-000000000010"

Write-Host "===== MODULE 6: ADMINISTRATION (admin) ====="
Call "14. Non-admin is refused"                  GET   "/admin/users" $an
Call "15. List users"                            GET   "/admin/users" $admin $null "ADMIN"
Call "16. Lock learner Binh"                     PATCH "/admin/users/$binh/status" $admin @{ status = "LOCKED"; reason = "Posted spam" } "ADMIN"
Call "17. Lock yourself (expect CANNOT_LOCK_SELF)" PATCH "/admin/users/$admin/status" $admin @{ status = "LOCKED" } "ADMIN"
Call "18. Unlock learner Binh"                   PATCH "/admin/users/$binh/status" $admin @{ status = "ACTIVE" } "ADMIN"
Call "19. Hide a course"                         PATCH "/admin/courses/$db/visibility" $admin @{ visibility = "HIDDEN"; reason = "Copyright complaint" } "ADMIN"
Call "20. Enrol in the hidden course (expect error)" POST "/learning/courses/$db/enrolment" $binh
Call "21. Restore the course"                    PATCH "/admin/courses/$db/visibility" $admin @{ visibility = "PUBLISHED" } "ADMIN"
Call "22. Open reports"                          GET   "/admin/reports" $admin $null "ADMIN"
Call "23. Resolve a report (remove content)"     POST  "/admin/reports/$report1/resolution" $admin @{ decision = "REMOVE_CONTENT"; note = "Spam" } "ADMIN"
Call "24. Resolve it again (expect REPORT_ALREADY_RESOLVED)" POST "/admin/reports/$report1/resolution" $admin @{ decision = "DISMISS" } "ADMIN"
Call "25. Dashboard"                             GET   "/admin/dashboard" $admin $null "ADMIN"
Call "26. Audit log"                             GET   "/admin/audit-log" $admin $null "ADMIN"
Stop-Transcript | Out-Null
