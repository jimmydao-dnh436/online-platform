import { useEffect } from "react";

export const APP_NAME = "LearnAnywhere";

/**
 * Sets document.title to "<title> | LearnAnywhere". A single-page app never reloads, so without
 * this every route would keep the tab title (and the screen-reader page name) of the first page.
 */
export const usePageTitle = (title: string | undefined) => {
  useEffect(() => {
    document.title = title ? `${title} | ${APP_NAME}` : APP_NAME;
  }, [title]);
};
