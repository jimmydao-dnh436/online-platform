import Navbar from "../components/Navbar"
import Footer from "../components/Footer"


function Home() {

  return (
    <>
      <Navbar />
      <main className="bg-background min-h-screen pt-6">
        <div className='text-[50px]'>Hello Guest</div>
      </main>
      <Footer/>
    </>
  )
}

export default Home
