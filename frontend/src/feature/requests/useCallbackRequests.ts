import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

const CALLBACK_REQUESTS_QUERY_KEY = ['callback-requests'];

/** The callback requests: those to handle, the oldest first, then the handled ones, the latest handled first. */
export function useCallbackRequests() {
  return useQuery({
    queryKey: CALLBACK_REQUESTS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/callback-requests');
      if (!response.ok || data === undefined) {
        throw new Error(`Callback requests request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** Marks a request as handled, or puts it back among the ones to handle; it ends once the list is up to date. */
export function useChangeCallbackRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, handled }: { id: string; handled: boolean }) => {
      const { response } = await apiClient.PATCH('/callback-requests/{id}', {
        params: { path: { id } },
        body: { handled },
      });
      if (!response.ok) {
        throw new Error(`Changing a callback request failed with HTTP ${String(response.status)}`);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: CALLBACK_REQUESTS_QUERY_KEY }),
  });
}
