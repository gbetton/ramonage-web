import { useMutation } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

/** Too many requests came from the same address: nothing was stored, and it works again within an hour. */
export class TooManyRequestsError extends Error {}

/** Sends the callback request of a visitor. */
export function useRequestCallback() {
  return useMutation({
    mutationFn: async (request: components['schemas']['CallbackRequest']) => {
      const { response } = await apiClient.POST('/callback', { body: request });
      if (response.status === 429) {
        throw new TooManyRequestsError('Too many callback requests');
      }
      if (!response.ok) {
        throw new Error(`Callback request failed with HTTP ${String(response.status)}`);
      }
    },
    // Without a network, sending fails at once and says so, rather than wait for it without a word.
    networkMode: 'always',
  });
}
