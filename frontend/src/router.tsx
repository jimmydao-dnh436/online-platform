import Home from './features/Home.tsx'
import LogIn from './features/auth/LogIn.tsx' 
import Register from './features/auth/Register.tsx'
import AdminHome from './features/admin/AdminHome.tsx'
import UserHome from './features/user/UserHome.tsx'
import Barrier from './services/barrier.tsx'
import Users from './features/admin/Users.tsx'
import { createBrowserRouter, createRoutesFromElements, Route } from 'react-router-dom'

const router = createBrowserRouter(
  createRoutesFromElements(
    <>
      <Route path="/" element={<Home/>} />
      <Route path="/auth/login" element={<LogIn/>}/>
      <Route path="auth/register" element={<Register/>}/>
      <Route element={<Barrier requiredRole='USER'/>}>
        <Route path="/user" element={<UserHome/>}/>
      </Route>
      <Route element={<Barrier requiredRole='ADMIN'/>}>
        <Route path="/admin" element={<AdminHome/>}/>
        <Route path="/admin/users" element={<Users/>}/>
      </Route>
    </>
  )
)

export default router;