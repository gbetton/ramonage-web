import { useQuery } from '@tanstack/react-query';
import { useDebouncedValue } from '../../common/useDebouncedValue';

/** The back end gives no suggestion for less. */
const MIN_SEARCH_LENGTH = 3;

/** Waits for a pause in the typing before asking, so as not to send a request per key. */
const TYPING_PAUSE_MS = 250;

/** What the back end is asked for the text typed, one constant for each kind of suggestions. */
export interface SuggestionSource<T> {
  /** Tells the kinds apart in the cache. */
  name: string;
  ask: (text: string, signal: AbortSignal) => Promise<{ data?: T[]; response: Response }>;
}

/** The suggestions of the source that look like the text typed; none while [enabled] is false. */
export function useSuggestions<T>(source: SuggestionSource<T>, text: string, enabled: boolean) {
  const query = useDebouncedValue(text.trim(), TYPING_PAUSE_MS);
  const searching = enabled && query.length >= MIN_SEARCH_LENGTH;
  return useQuery<T[]>({
    queryKey: [source.name, query],
    queryFn: async ({ signal }) => {
      const { data, response } = await source.ask(query, signal);
      if (!response.ok || data === undefined) {
        throw new Error(`Suggestions of ${source.name} failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    enabled: searching,
    // Keeps the previous suggestions shown until those of the new text arrive, so that the list does not close and
    // reopen at each pause; but none once the search stops, so that a text too short shows nothing.
    placeholderData: (previous) => (searching ? previous : undefined),
    // The same text gives the same suggestions for the time of a visit.
    staleTime: Infinity,
    retry: false,
  });
}
