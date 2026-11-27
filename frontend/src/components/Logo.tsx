import logo from "../assets/logo.svg"
import { NavLink } from "react-router-dom"

const Logo = () => {
  return (
    <div className="flex items-center gap-3 pb-4">
        <img src={logo} alt="Logo" />
        <NavLink to="/" className="text-2xl">Learn Any Where</NavLink>
    </div>
  )
}

export default Logo