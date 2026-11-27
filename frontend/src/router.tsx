import Home from './features/Home.tsx'
import SignIn from './features/auth/SignIn.tsx' 
import SignUp from './features/auth/SignUp.tsx'
import { createBrowserRouter, createRoutesFromElements, Route } from 'react-router-dom'

const router = createBrowserRouter(
  createRoutesFromElements(
    <>
      <Route path="/" element={<Home/>} />
      <Route path="/auth/signin" element={<SignIn/>}/>
      <Route path="auth/signup" element={<SignUp/>}/>
    </>
  )
)

export default router;