import type { RouteObject } from "react-router-dom";
import MyLearning from "./MyLearning";
import Player from "./Player";

// Mount contract: router.tsx places these routes under RequireAuth + AppLayout (login required).
// Paths are absolute. `/learn` is also where a non-admin lands after login.
export const learningRoutes: RouteObject[] = [
  { path: "/learn", element: <MyLearning /> },
  { path: "/learn/:courseId", element: <Player /> },
];
