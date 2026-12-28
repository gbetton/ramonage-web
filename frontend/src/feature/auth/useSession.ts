import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type Session = components['schemas']['Session'];

export const SESSION_QUERY_KEY = ['session'];

/**
 * Who is signed in (nobody, an administrator or a customer), and whether the public site is open. Anyone can ask, unlike
 * the signed-in administrator.
 */
export function useSession() {
  return useQuery({
    queryKey: SESSION_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/session');
      if (!response.ok || data === undefined) {
        throw new Error(`Session request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // Asked again on each visit: an answer kept from before signing out would send the visitor to the app, and one
    // kept from before the public site was opened or closed would be wrong.
    gcTime: 0,
    // Asked once by a page and what surrounds it, which share the answer.
    refetchOnMount: false,
  });
}
