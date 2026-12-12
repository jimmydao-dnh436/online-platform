type PlatFormRole = "USER" | "ADMIN";
type AccountStatus = "ACTIVE" | "LOCKED";

export interface CourseFigures {
    courseId: string;
    title: string;
    status: string;
    enrolments: number;
    active: number;
    completed: number;
    dropped: number;
    completionRate: number;
    averageProgressPercent: number;
}

export interface Figures {
    totalEnrolments: number;
    newEnrolmentsLast30Days: number;
    completionsLast30Days: number;
    activeLearnersLast7Days: number;
    averageCompletionRate: number;
}

export interface DashboardResponse {
    courses: CourseFigures[];
    figures: Figures;
    generatedAt: string;
}

export interface AdminCourseResponse {
    id : string;
    title : string;
    status: string;
    ownerId : string;
    ownerName : string;
    thumbnailUrl : string;
}

export interface ProfileResponse {
    id : string
    username : string
    email : string;
    displayName : string;
    platformRole : PlatFormRole;
    status : AccountStatus
    createdAt : string;
}

export interface UserAccountView {
    id : string;
    username : string;
    email : string;
    displayName : string;
    status : string;
    createdAt : string;
}

export interface Page {
    size : number;
    number : number;
    totalElements : number;
    totalPages : number;
}

export interface PageResponse<T> {
    content : T[];
    page : Page;
}

export interface ContentReportView {
    id : string;
    commentId : string;
    commentExcerpt : string;
    commentAuthorId : string;
    courseId : string;
    lessonId : string;
    reporterId : string;
    reason : string;
    status : string;
    createdAt : string;
    resolvedAt : string;
}

