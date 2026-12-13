import logo from "../assets/logo.svg"

const Logo = () => {
  return (
    <div className="flex items-center gap-3 pb-1">
        {/* Decorative: the adjacent text (or the parent link's aria-label) already names the brand. */}
        <img src={logo} alt="" />
        <p className="text-xl md:text-2xl">LearnAnywhere</p>
    </div>
  )
}

export default Logo
