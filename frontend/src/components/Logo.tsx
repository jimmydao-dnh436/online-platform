import logo from "../assets/logo.svg"

const Logo = () => {
  return (
    <div className="flex items-center gap-2.5 pb-1">
      <img src={logo} alt="" className="h-8 w-8 object-contain" />
      <p className="text-xl md:text-2xl font-semibold tracking-tight text-slate-900">
          LearnAnywhere
      </p>
    </div>
  )
}

export default Logo
