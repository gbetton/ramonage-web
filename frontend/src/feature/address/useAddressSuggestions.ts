import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { useDebouncedValue } from '../../common/useDebouncedValue';

export type AddressSuggestion = components['schemas']['AddressSuggestion'];

/** The back end gives no suggestion for less. */
export const MIN_ADDRESS_SEARCH_LENGTH = 3;

/** Waits for a pause in the typing before asking, so as not to send a request per key. */
const TYPING_PAUSE_MS = 250;

/** French addresses that look like the text typed, from the Base Adresse Nationale; none while [enabled] is false. */
export function useAddressSuggestions(text: string, enabled: boolean) {
  const query = useDebouncedValue(text.trim(), TYPING_PAUSE_MS);
  const searching = enabled && query.length >= MIN_ADDRESS_SEARCH_LENGTH;
  return useQuery({
    queryKey: ['addresses', query],
    queryFn: async ({ signal }) => {
      const { data, response } = await apiClient.GET('/addresses', { params: { query: { q: query } }, signal });
      if (!response.ok || data === undefined) {
        throw new Error(`Address suggestions failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    enabled: searching,
    // Keeps the previous addresses shown until those of the new text arrive, so that the list does not close and
    // reopen at each pause; but none once the search stops, so that a text too short shows nothing.
    placeholderData: (previous) => (searching ? previous : undefined),
    // The same text gives the same addresses for the time of a visit.
    staleTime: Infinity,
    retry: false,
  });
}
