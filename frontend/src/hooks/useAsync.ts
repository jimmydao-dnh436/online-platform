import { useCallback, useEffect, useState } from "react";

export interface AsyncState<T> {
  /**
   * Result for the current deps. After a deps change it is undefined until the new request
   * settles, unless `keepPreviousData` is set. A plain reload() keeps showing the old data.
   */
  data: T | undefined;
  /** Error of the latest request, or undefined while loading or after success. */
  error: unknown;
  loading: boolean;
  /** Runs the loader again (e.g. after an error or a mutation). */
  reload: () => void;
}

// What a finished request remembers about itself, so "loading" can be derived instead of stored.
interface Settled<T> {
  deps: ReadonlyArray<unknown>;
  reloadKey: number;
  data: T | undefined;
  error: unknown;
}

const sameDeps = (a: ReadonlyArray<unknown>, b: ReadonlyArray<unknown>) =>
  a.length === b.length && a.every((value, index) => Object.is(value, b[index]));

/**
 * Minimal data-loading hook (no react-query). Runs `loader` on mount and whenever `deps` change,
 * and aborts the request when the component unmounts or the deps change, so a slow old response
 * can never overwrite a newer one.
 *
 * Stale data: by default a deps change hides the previous result, so a screen keyed by an id
 * (course, lesson) never shows the previous item's content while the next one loads. Paginated or
 * filtered lists pass `{ keepPreviousData: true }` to keep the old page on screen instead of
 * flashing a spinner.
 *
 * `loader` receives an AbortSignal; pass it to apiJson as `{ signal }`.
 * Example: const { data, error, loading } = useAsync((signal) => apiJson<Page<Course>>("/courses", { signal }), [page]);
 */
export const useAsync = <T>(
  loader: (signal: AbortSignal) => Promise<T>,
  deps: ReadonlyArray<unknown>,
  { keepPreviousData = false }: { keepPreviousData?: boolean } = {},
): AsyncState<T> => {
  const [settled, setSettled] = useState<Settled<T> | null>(null);
  // Bumping this counter re-triggers the effect for reload().
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    // State is only set from the promise callbacks (never synchronously in the effect body).
    loader(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setSettled({ deps, reloadKey, data, error: undefined });
      },
      (error: unknown) => {
        if (!controller.signal.aborted) setSettled({ deps, reloadKey, data: undefined, error });
      },
    );

    return () => controller.abort();
    // `loader` is intentionally excluded: callers pass an inline arrow, and `deps` is the explicit
    // list of values the request depends on.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, reloadKey]);

  const reload = useCallback(() => setReloadKey((key) => key + 1), []);

  // A result only counts when it belongs to the current deps and reload counter.
  const current =
    settled !== null && settled.reloadKey === reloadKey && sameDeps(settled.deps, deps);

  // Data from a request with other deps is "previous" data: hide it unless the caller opted in.
  const visible = settled !== null && (keepPreviousData || sameDeps(settled.deps, deps));

  return {
    data: visible ? settled.data : undefined,
    error: current ? settled.error : undefined,
    loading: !current,
    reload,
  };
};
