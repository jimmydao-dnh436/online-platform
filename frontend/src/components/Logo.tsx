import logo from "../assets/logo.svg"

const Logo = () => {
  return (
    <div className="flex items-center gap-3 pb-4">
        <img src={logo} alt="Logo" />
        <p className="text-2xl">Learn Any Where</p>
    </div>
  )
}

export default Logo