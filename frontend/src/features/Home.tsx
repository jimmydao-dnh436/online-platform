import { ArrowRight, CheckCircle2, Compass, GraduationCap, Search, WifiOff } from "lucide-react";
import { useState, type CSSProperties, type FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAsync } from "../hooks/useAsync";
import { listCategories, listCourses } from "../services/courseService";
import CourseCard from "./catalog/CourseCard";
import Thumbnail from "./catalog/Thumbnail";
import { useAuth } from "../useAuth";

const action = "inline-flex min-h-12 items-center justify-center gap-2 rounded-xl px-6 py-3 font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700";

const Home = () => {
  const { isAuthenticated, isLoading } = useAuth();
  const featured = useAsync((signal) => listCourses({ page: 0, size: 6, sort: "NEWEST" }, signal), []);
  const categories = useAsync((signal) => listCategories(signal), []);
  const navigate = useNavigate();
  const [query, setQuery] = useState("");
  // Up to three courses for the decorative preview on wide screens.
  const heroCourses = featured.data?.content.slice(0, 3) ?? [];
  const onSearch = (event: FormEvent) => {
    event.preventDefault();
    const term = query.trim();
    navigate(term ? `/courses?search=${encodeURIComponent(term)}` : "/courses");
  };
  return <div>
    <section className="overflow-hidden bg-gradient-to-br from-[#0b234c] via-[#143a70] to-[#246d93] text-white">
      <div className="page-shell grid gap-10 py-16 sm:py-24 lg:grid-cols-[1.15fr_0.85fr] lg:items-center">
        <div className="rise">
          <p className="inline-flex items-center gap-2 rounded-full border border-white/25 bg-white/10 px-4 py-2 text-sm font-medium"><GraduationCap size={18} aria-hidden="true" /> A clearer path to learning</p>
          <h1 className="mt-6 max-w-2xl text-4xl font-bold leading-tight tracking-tight sm:text-5xl">Learn at your pace. Keep every step in sight.</h1>
          <p className="mt-5 max-w-xl text-lg leading-relaxed text-blue-100">Explore practical courses, pick up where you left off, and check what you have learned in one place.</p>
          {/* Search box in the hero: submits to the catalogue, which reads ?search= (same parameter the navbar uses). */}
          <form role="search" aria-label="Search courses" onSubmit={onSearch} className="mt-7 flex max-w-xl overflow-hidden rounded-xl bg-white shadow-lg focus-within:ring-4 focus-within:ring-white/40">
            <label htmlFor="hero-search" className="sr-only">What do you want to learn?</label>
            <input id="hero-search" type="search" value={query} onChange={(event) => setQuery(event.target.value)} maxLength={100} placeholder="Try “SQL”" className="min-w-0 flex-1 px-4 py-3 text-base text-slate-900 placeholder:text-slate-500 focus:outline-none" />
            <button type="submit" className="m-1.5 inline-flex items-center gap-2 rounded-lg bg-blue-700 px-5 font-semibold text-white hover:bg-blue-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-900"><Search size={18} aria-hidden="true" />Search</button>
          </form>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link to="/courses" className={`${action} hero-primary bg-white text-[#103e78] hover:bg-blue-50`}>Explore courses <ArrowRight size={18} aria-hidden="true" /></Link>
            {!isLoading && <Link to={isAuthenticated ? "/learn" : "/auth/register"} className={`${action} border border-white/50 text-white hover:bg-white/10`}>{isAuthenticated ? "Continue learning" : "Create an account"}</Link>}
          </div>
        </div>
        {heroCourses.length > 0 && <div className="hidden grid-cols-2 gap-4 lg:grid" aria-hidden="true">
          {/* Decorative preview of real published courses; the clickable cards are in the section below. */}
          {heroCourses.map((course, index) => <div key={course.id} style={{ "--i": index + 1 } as CSSProperties} className={`rise overflow-hidden rounded-2xl border border-white/20 bg-white/10 shadow-2xl ${index === 0 ? "row-span-2" : ""}`}>
            <Thumbnail url={course.thumbnailUrl} alt="" seed={course.title} className={`w-full ${index === 0 ? "h-full min-h-64" : "aspect-video"}`} />
          </div>)}
        </div>}
      </div>
    </section>
    <section className="border-b border-slate-200 bg-white" aria-labelledby="categories-title">
      <div className="page-shell py-8">
        <h2 id="categories-title" className="text-lg font-bold text-slate-950">Explore categories</h2>
        {/* Each chip opens the catalogue already filtered by that category (?category=<id>). */}
        <ul className="mt-4 flex flex-wrap gap-2">
          {categories.data?.map((category) => <li key={category.id}><Link to={`/courses?category=${category.id}`} className="inline-flex rounded-full border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-800 transition-colors hover:border-blue-600 hover:text-blue-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700">{category.title}</Link></li>)}
          <li><Link to="/courses" className="inline-flex items-center gap-1 rounded-full px-4 py-2 text-sm font-semibold text-blue-800 hover:underline">All courses <ArrowRight size={15} aria-hidden="true" /></Link></li>
        </ul>
      </div>
    </section>
    <section className="page-shell py-14 sm:py-20" aria-labelledby="featured-title">
      <div className="flex flex-wrap items-end justify-between gap-4"><div><p className="text-sm font-bold uppercase tracking-widest text-blue-700">Start here</p><h2 id="featured-title" className="mt-2 text-3xl font-bold text-slate-950">Recently published courses</h2><p className="mt-2 text-slate-600">Choose a topic that fits your next goal.</p></div><Link to="/courses" className="inline-flex items-center gap-2 font-semibold text-blue-800 hover:underline">All courses <ArrowRight size={17} aria-hidden="true" /></Link></div>
      {featured.loading && <p role="status" className="mt-8 text-slate-600">Loading courses…</p>}
      {featured.error !== undefined && <p role="status" className="mt-8 rounded-xl border border-slate-200 bg-white p-5 text-slate-700">Courses are unavailable right now. You can still browse the catalogue.</p>}
      {featured.data?.content.length === 0 && <p className="mt-8 rounded-xl border border-slate-200 bg-white p-5 text-slate-700">New courses are on their way. Explore the catalogue to see all available topics.</p>}
      {featured.data && featured.data.content.length > 0 && <ul className="mt-8 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">{featured.data.content.map((course, index) => <CourseCard key={course.id} course={course} index={index} />)}</ul>}
    </section>
    <section className="border-t border-slate-200 bg-white"><div className="page-shell grid gap-5 py-12 md:grid-cols-3"><div className="rounded-2xl bg-blue-50 p-6"><Compass className="text-blue-700" aria-hidden="true" /><h2 className="mt-4 text-lg font-bold">Find your route</h2><p className="mt-2 text-slate-600">Search and filter courses by topic and level.</p></div><div className="rounded-2xl bg-teal-50 p-6"><CheckCircle2 className="text-teal-700" aria-hidden="true" /><h2 className="mt-4 text-lg font-bold">See your progress</h2><p className="mt-2 text-slate-600">Your learning space shows what is complete and what comes next.</p></div><div className="rounded-2xl bg-indigo-50 p-6"><WifiOff className="text-indigo-700" aria-hidden="true" /><h2 className="mt-4 text-lg font-bold">Keep studying</h2><p className="mt-2 text-slate-600">Save unlocked lessons on this device for times without a connection.</p></div></div></section>
  </div>;
};

export default Home;
