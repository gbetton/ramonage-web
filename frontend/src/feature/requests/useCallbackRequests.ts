import { keepPreviousData, type QueryClient, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { CUSTOMERS_QUERY_KEY, throwIfEmailUsed, type CustomerDetails } from '../customer/useCustomers';
import { WAITING_COUNTS_QUERY_KEY } from './useWaitingCounts';

export type ReceivedCallbackRequest = components['schemas']['ReceivedCallbackRequest'];

const CALLBACK_REQUESTS_QUERY_KEY = ['callback-requests'];

/** Whether a request is still to handle. */
export function isToHandle(request: ReceivedCallbackRequest) {
  return request.handledAt === undefined;
}

/**
 * The page [page], from 1, of the callback requests that match [search], with how many there are in all and to handle:
 * those to handle, the oldest first, then the handled ones, the latest handled first. The previous page stays shown
 * while the next one loads.
 */
export function useCallbackRequestPage(page: number, search: string) {
  const wanted = search.trim();
  return useQuery({
    queryKey: [...CALLBACK_REQUESTS_QUERY_KEY, page, wanted],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/callback-requests/page', {
        params: { query: { page, ...(wanted === '' ? {} : { search: wanted }) } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Callback request page request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

/** The lists, and the number in the menu: asked again after a change. */
function refreshCallbackRequests(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: CALLBACK_REQUESTS_QUERY_KEY }),
    queryClient.invalidateQueries({ queryKey: WAITING_COUNTS_QUERY_KEY }),
  ]);
}

/** Marks a request as handled, or puts it back among the ones to handle; it ends once the lists are up to date. */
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
    onSettled: () => refreshCallbackRequests(queryClient),
  });
}

/** Adds the customer of the request [id], which is then handled, and returns them once the lists are up to date. */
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
        refreshCallbackRequests(queryClient),
        queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
      ]),
  });
}
