import Navbar from "../components/Navbar"
import Users from "./admin/Users"

function Home() {

  return (
    <>
      <Navbar />
      <div className='text-[50px]'>Hello World</div>
      <Users />
    </>
  )
}

export default Home
