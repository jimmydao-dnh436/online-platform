import Home from './features/Home.tsx'
import SignIn from './features/auth/SignIn.tsx' 
import SignUp from './features/auth/SignUp.tsx'
import AdminHome from './features/admin/AdminHome.tsx'
import UserHome from './features/user/UserHome.tsx'
import Barrier from './services/barrier.tsx'
import Users from './features/admin/Users.tsx'
import { createBrowserRouter, createRoutesFromElements, Route } from 'react-router-dom'

const router = createBrowserRouter(
  createRoutesFromElements(
    <>
      <Route path="/" element={<Home/>} />
      <Route path="/auth/signin" element={<SignIn/>}/>
      <Route path="auth/signup" element={<SignUp/>}/>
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