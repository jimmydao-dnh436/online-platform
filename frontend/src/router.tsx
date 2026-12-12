import Home from './features/Home.tsx'
import LogIn from './features/auth/LogIn.tsx' 
import Register from './features/auth/Register.tsx'
import AdminHome from './features/admin/AdminHome.tsx'
import UserHome from './features/user/UserHome.tsx'
import Barrier from './services/barrier.tsx'
import Dashboard from './features/admin/Dashboard.tsx'
import UserMgr from './features/admin/UserMgr.tsx'
import CourseMgr from './features/admin/CourseMgr.tsx'
import ReportMgr from './features/admin/ReportMgr.tsx'
import AuditLog from './features/admin/AuditLog.tsx'
import { createBrowserRouter, createRoutesFromElements, Route } from 'react-router-dom'

const router = createBrowserRouter(
  createRoutesFromElements(
    <>
      <Route path="/" element={<Home/>} />
      <Route path="/auth/login" element={<LogIn/>}/>
      <Route path="auth/register" element={<Register/>}/>
      {/*<Route element={<Barrier requiredRole='USER'/>}>*/}
        <Route path="/user" element={<UserHome/>}/>
      {/*</Route>*/}
      {/*<Route element={<Barrier requiredRole='ADMIN'/>}>*/}
        <Route path="/admin" element={<AdminHome/>}>
          <Route index element={<Dashboard />} />
          <Route path="users" element={<UserMgr />} />
          <Route path="courses" element={<CourseMgr />} />
          <Route path="reports" element={<ReportMgr />} />
          <Route path="audit-log" element={<AuditLog />} />
        </Route>
      {/*</Route>*/}
    </>
  )
)

export default router;