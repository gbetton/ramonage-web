import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/**
 * How long the roads stay fresh when they are all known: an address rarely moves, nor does the road to it. A road
 * missing, such as to an address saved a few seconds ago and not located yet, is asked again at the next opening.
 */
const DISTANCES_STALE_TIME = 10 * 60 * 1000;

/**
 * The length of the road by car, in meters, from the customer to each of the others whose road is known. Nothing is
 * asked without a customer, nor without others.
 */
export function useDistances(customerId: string | undefined, others: readonly string[]) {
  const to = [...new Set(others)].filter((other) => other !== customerId).sort();
  return useQuery({
    queryKey: ['distances', customerId, to],
    enabled: customerId !== undefined && to.length > 0,
    staleTime: (query) => (query.state.data?.size === to.length ? DISTANCES_STALE_TIME : 0),
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/{id}/distances', {
        params: { path: { id: customerId ?? '' }, query: { to } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Distances request failed with HTTP ${String(response.status)}`);
      }
      return new Map(
        data.flatMap(({ customerId: other, meters }) => (meters === undefined ? [] : [[other, meters] as const])),
      );
    },
  });
}
