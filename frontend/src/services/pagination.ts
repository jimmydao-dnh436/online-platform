// Paging contract shared by all list endpoints.
//
// The backend has three Java types for it, but they serialise to the SAME JSON:
//   - course.dto.response.PageResponse   -> { content, page: { size, number, totalElements, totalPages } }
//   - assessment.dto.PageResponse        -> same shape (its meta record is named PageMetadata)
//   - org.springframework.data.web.PagedModel (admin, interaction, learning controllers) -> same shape
// So one TypeScript type covers all of them. `number` is 0-based; the server clamps `size` to 1..50
// (default 20) through shared.web.Pages. Only the Java names differ, never the wire format.

export interface PageMeta {
  size: number;
  /** Zero-based index of the current page. */
  number: number;
  totalElements: number;
  totalPages: number;
}

export interface Page<T> {
  content: T[];
  page: PageMeta;
}

/** Query parameters accepted by every paged endpoint. */
export interface PageParams {
  page?: number;
  size?: number;
}

/** Builds a query string (with leading "?") and skips undefined/null/empty values. */
export const toQuery = (
  params: Record<string, string | number | boolean | null | undefined>,
): string => {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== "") {
      search.set(key, String(value));
    }
  }
  const text = search.toString();
  return text ? `?${text}` : "";
};
