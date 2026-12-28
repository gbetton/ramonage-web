import { useState } from 'react';

/** The page shown of a list, from 1, and how to change it; a new search starts again from the first one. */
export function usePage(searched: string) {
  const [page, setPage] = useState(1);
  // Set while rendering, as React advises for a state that follows another.
  const [pagedSearch, setPagedSearch] = useState(searched);
  if (searched !== pagedSearch) {
    setPagedSearch(searched);
    setPage(1);
  }
  return [page, setPage] as const;
}
