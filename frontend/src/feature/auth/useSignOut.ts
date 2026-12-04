import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import { CURRENT_ADMIN_QUERY_KEY } from './useCurrentAdmin';

/** Ends the session; the protected pages then send the browser to the sign-in screen. */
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
    },
  });
}
