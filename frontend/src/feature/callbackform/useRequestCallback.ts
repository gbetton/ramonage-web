import { useMutation } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { CallbackRequest } from './callbackRequest';

/** Sends the callback request of a visitor. */
export function useRequestCallback() {
  return useMutation({
    mutationFn: async (request: CallbackRequest) => {
      const { response } = await apiClient.POST('/callback', { body: request });
      if (!response.ok) {
        throw new Error(`Callback request failed with HTTP ${String(response.status)}`);
      }
    },
    // Without a network, sending fails at once and says so, rather than wait for it without a word.
    networkMode: 'always',
  });
}
