import { useState, type FormEvent, type ReactNode } from "react";
import { Navigate, useSearchParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import {
  listCategories,
  listCourses,
  type CourseLevel,
  type CourseSort,
} from "../../services/courseService";
import CourseCard from "./CourseCard";
import { LEVEL_LABELS } from "./format";

const PAGE_SIZE = 12; // the server caps size at 50

const LEVELS = Object.keys(LEVEL_LABELS) as CourseLevel[];
const SORTS: { value: CourseSort; label: string }[] = [
  { value: "NEWEST", label: "Newest first" },
  { value: "LATEST", label: "Oldest first" },
];

// URL values are user-editable: anything that is not a known enum value falls back to "unset".
const parseLevel = (value: string | null): CourseLevel | undefined =>
  LEVELS.find((level) => level === value);
const parseSort = (value: string | null): CourseSort =>
  SORTS.find((sort) => sort.value === value)?.value ?? "NEWEST";
const parsePage = (value: string | null): number => {
  const page = Number.parseInt(value ?? "", 10);
  return Number.isFinite(page) && page > 0 ? page : 0;
};

/** A pill-shaped toggle button used for the filter rows. */
const Chip = ({ active, onClick, children }: { active: boolean; onClick: () => void; children: ReactNode }) => (
  <button
    type="button"
    aria-pressed={active}
    onClick={onClick}
    className={`rounded-full border px-4 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700 ${
      active
        ? "border-blue-700 bg-blue-700 text-white"
        : "border-gray-300 bg-white text-gray-800 hover:border-blue-600 hover:text-blue-800"
    }`}
  >
    {children}
  </button>
);

const FIELD =
  "rounded-lg border border-gray-300 bg-white px-3 py-2 text-base text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

// All filter state lives in the URL (?search=&category=&level=&sort=&page=) so a result page can be
// shared and the browser Back button works; `search` is the parameter the Navbar search box sets.
const CourseList = () => {
  const [params, setParams] = useSearchParams();
  const search = params.get("search")?.trim() ?? "";
  const categoryId = params.get("category") ?? "";
  const level = parseLevel(params.get("level"));
  const sort = parseSort(params.get("sort"));
  const page = parsePage(params.get("page"));

  // The text box is a draft until submitted. When the URL changes from outside (Navbar search),
  // the draft is reset during render, which is React's supported way to derive state from props.
  const [draft, setDraft] = useState(search);
  const [syncedSearch, setSyncedSearch] = useState(search);
  if (syncedSearch !== search) {
    setSyncedSearch(search);
    setDraft(search);
  }

  const categories = useAsync((signal) => listCategories(signal), []);
  const courses = useAsync(
    (signal) =>
      listCourses(
        {
          keyword: search,
          categoryId,
          level,
          sort,
          page,
          size: PAGE_SIZE,
        },
        signal,
      ),
    [search, categoryId, level, sort, page],
    { keepPreviousData: true },
  );

  // Changing any filter returns to the first page; empty values are dropped from the URL.
  const update = (changes: Record<string, string | undefined>) => {
    const next = new URLSearchParams(params);
    for (const [key, value] of Object.entries(changes)) {
      if (value) next.set(key, value);
      else next.delete(key);
    }
    if (!("page" in changes)) next.delete("page");
    setParams(next);
  };

  const submitSearch = (event: FormEvent) => {
    event.preventDefault();
    update({ search: draft.trim() || undefined });
  };

  const hasFilters = Boolean(search || categoryId || level);
  const result = courses.data;

  // A hand-edited or stale `?page=` beyond the last page returns no rows. Send the visitor to the
  // last page that exists (replace, so Back does not return to the empty one) instead of showing
  // "No courses yet" while a Pagination control would have worked.
  if (!courses.loading && !courses.error && result && result.content.length === 0) {
    const lastPage = result.page.totalPages - 1;
    if (page > 0 && lastPage >= 0 && page > lastPage) {
      const next = new URLSearchParams(params);
      if (lastPage > 0) next.set("page", String(lastPage));
      else next.delete("page");
      return <Navigate replace to={{ search: next.toString() }} />;
    }
  }

  return (
    <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
      <h1 className="text-3xl font-bold text-gray-900">Courses</h1>

      <form
        role="search"
        aria-label="Filter courses"
        onSubmit={submitSearch}
        className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-[2fr_1fr_auto]"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="course-search" className="text-sm font-medium text-gray-800">
            Search
          </label>
          <input
            id="course-search"
            type="search"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            placeholder="Title or description"
            maxLength={100}
            className={FIELD}
          />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="course-sort" className="text-sm font-medium text-gray-800">
            Sort by
          </label>
          <select
            id="course-sort"
            value={sort}
            // NEWEST is the server default, so it is kept out of the URL.
            onChange={(event) =>
              update({ sort: event.target.value === "NEWEST" ? undefined : event.target.value })
            }
            className={FIELD}
          >
            {SORTS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
        <div className="flex items-end">
          <Button type="submit" className="w-full sm:w-auto">
            Search
          </Button>
        </div>
      </form>

      {/* Filter chips: one tap per option, the active one is marked with aria-pressed. They change the same
          URL parameters (?category=, ?level=) the old drop-downs did, so shared links keep working. */}
      <div className="mt-5 space-y-3">
        <div role="group" aria-label="Filter by category" className="flex flex-wrap gap-2">
          <Chip active={!categoryId} onClick={() => update({ category: undefined })}>All topics</Chip>
          {categories.data?.map((category) => (
            <Chip
              key={category.id}
              active={categoryId === category.id}
              onClick={() => update({ category: categoryId === category.id ? undefined : category.id })}
            >
              {category.title}
            </Chip>
          ))}
        </div>
        <div role="group" aria-label="Filter by level" className="flex flex-wrap gap-2">
          <Chip active={!level} onClick={() => update({ level: undefined })}>Any level</Chip>
          {LEVELS.map((value) => (
            <Chip
              key={value}
              active={level === value}
              onClick={() => update({ level: level === value ? undefined : value })}
            >
              {LEVEL_LABELS[value]}
            </Chip>
          ))}
        </div>
      </div>

      <div className="mt-6" aria-live="polite" aria-busy={courses.loading}>
        {courses.loading && !result && (
          <div className="flex justify-center py-16">
            <Spinner size={32} label="Loading courses" />
          </div>
        )}

        {Boolean(courses.error) && (
          <ErrorMessage error={courses.error} onRetry={courses.reload} />
        )}

        {!courses.error && result && result.content.length === 0 && (
          <EmptyState
            title={hasFilters ? "No courses match your filters" : "No courses yet"}
            description={
              hasFilters
                ? "Try a different search term or clear the filters."
                : "Published courses will show up here."
            }
            action={
              hasFilters ? (
                <Button variant="secondary" onClick={() => setParams(new URLSearchParams())}>
                  Clear filters
                </Button>
              ) : undefined
            }
          />
        )}

        {!courses.error && result && result.content.length > 0 && (
          <>
            <p className="mb-3 text-sm text-gray-700">
              {result.page.totalElements}{" "}
              {result.page.totalElements === 1 ? "course" : "courses"}
              {courses.loading ? " (updating…)" : ""}
            </p>
            <ul className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              {result.content.map((course, index) => (
                <CourseCard key={course.id} course={course} index={index} />
              ))}
            </ul>
            <div className="mt-8">
              <Pagination
                page={result.page}
                onChange={(next) => update({ page: next > 0 ? String(next) : undefined })}
              />
            </div>
          </>
        )}
      </div>
    </div>
  );
};

export default CourseList;
