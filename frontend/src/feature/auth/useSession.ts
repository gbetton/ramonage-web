import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/** Who is signed in: nobody, an administrator or a customer. Anyone can ask, unlike the signed-in administrator. */
export function useSession() {
  return useQuery({
    queryKey: ['session'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/session');
      if (!response.ok || data === undefined) {
        throw new Error(`Session request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // Asked again on each visit: an answer kept from before signing out would send the visitor to the app.
    gcTime: 0,
  });
}
