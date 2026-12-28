import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { CUSTOMERS_QUERY_KEY, throwIfEmailUsed, type CustomerDetails } from '../customer/useCustomers';

export type ReceivedCallbackRequest = components['schemas']['ReceivedCallbackRequest'];

const CALLBACK_REQUESTS_QUERY_KEY = ['callback-requests'];

/** Whether a request is still to handle. */
export function isToHandle(request: ReceivedCallbackRequest) {
  return request.handledAt === undefined;
}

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

/** The number of requests to handle, or 0 while it is not known: before the first answer, or after a failure. */
export function useToHandleCount() {
  const { data, isError } = useCallbackRequests();
  return isError || data === undefined ? 0 : data.filter(isToHandle).length;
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

/** Adds the customer of the request [id], which is then handled, and returns them once both lists are up to date. */
export function useCreateCustomer(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (details: CustomerDetails) => {
      const { data, error, response } = await apiClient.POST('/callback-requests/{id}/customer', {
        params: { path: { id } },
        body: details,
      });
      throwIfEmailUsed(error);
      if (!response.ok || data === undefined) {
        throw new Error(`Creating the customer of a callback request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // After a failure too: another administrator may have created the customer meanwhile.
    onSettled: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: CALLBACK_REQUESTS_QUERY_KEY }),
        queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
      ]),
  });
}
