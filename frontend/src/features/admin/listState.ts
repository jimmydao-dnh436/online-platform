import { useState } from "react";
import type { Page } from "../../services/pagination";

/**
 * Current page index that resets to 0 whenever `filterKey` changes. The page is stored together
 * with the key it was chosen under, so a filter change needs no effect and no extra render.
 */
export const usePageFor = (filterKey: string): [number, (page: number) => void] => {
  const [state, setState] = useState({ key: filterKey, page: 0 });
  const page = state.key === filterKey ? state.page : 0;
  return [page, (next) => setState({ key: filterKey, page: next })];
};

interface Patches<T> {
  source: Page<T> | undefined;
  rows: Record<string, T>;
}

/**
 * Lets a page show the server's answer for one row right after an action, before the list is
 * reloaded. Patches are tied to the exact page object they were made on, so as soon as a reload
 * delivers a new page object the patches are ignored and the fresh server data wins.
 */
export const usePatchedRows = <T extends { id: string }>(data: Page<T> | undefined) => {
  const [patches, setPatches] = useState<Patches<T>>({ source: undefined, rows: {} });

  const rows = (data?.content ?? []).map((row) =>
    patches.source === data ? (patches.rows[row.id] ?? row) : row,
  );

  const patch = (updated: T) =>
    setPatches((current) => ({
      source: data,
      rows: { ...(current.source === data ? current.rows : {}), [updated.id]: updated },
    }));

  return { rows, patch };
};
