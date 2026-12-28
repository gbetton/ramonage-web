import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import { CURRENT_ADMIN_QUERY_KEY } from './useCurrentAdmin';
import { SESSION_QUERY_KEY, type Session } from './useSession';

/** Ends the session of an administrator or a customer; the protected pages then lead to the sign-in of each. */
export function useSignOut() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const { response } = await apiClient.POST('/logout');
      if (!response.ok) {
        throw new Error(`Sign-out failed with HTTP ${String(response.status)}`);
      }
    },
    onSuccess: () => {
      queryClient.setQueryData(CURRENT_ADMIN_QUERY_KEY, null);
      queryClient.setQueryData<Session>(
        SESSION_QUERY_KEY,
        (session) => session && { ...session, signedInAs: 'nobody' },
      );
    },
    // The session may have ended by itself meanwhile, which refuses the sign-out: the page then learns it.
    onError: () => queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
  });
}
