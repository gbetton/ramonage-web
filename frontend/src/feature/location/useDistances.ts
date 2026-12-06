import { useQueries, type UseQueryResult } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

/**
 * How long the roads stay fresh when they are all known: an address rarely moves, nor does the road to it. A road
 * missing, such as to an address saved a few seconds ago and not located yet, is asked again at the next opening.
 */
const DISTANCES_STALE_TIME = 10 * 60 * 1000;

/**
 * The most customers the back end takes at once. Their identifiers go in the address of the request, which servers
 * keep short: a month of appointments is asked in several requests.
 */
const MAX_OTHERS = 50;

/** The road by car to a customer: its length, in meters, and how long it takes to drive, in seconds. */
export interface Road {
  meters: number;
  seconds: number;
}

/** The roads to the others, whose road is known. */
type Roads = Map<string, Road>;

/** The roads of every request, as one: known once every request is answered. */
function combineRoads(results: UseQueryResult<Roads>[]) {
  const isSuccess = results.length > 0 && results.every((result) => result.isSuccess);
  return {
    data: isSuccess ? new Map(results.flatMap((result) => [...result.data])) : undefined,
    isSuccess,
    isLoading: results.some((result) => result.isLoading),
    isFetching: results.some((result) => result.isFetching),
  };
}

/**
 * The road by car from the customer to each of the others whose road is known, asked 50 at a time. Nothing is asked
 * without a customer, nor without others.
 */
export function useDistances(customerId: string | undefined, others: readonly string[]) {
  const to = [...new Set(others)].filter((other) => other !== customerId).sort();
  const batches =
    customerId === undefined
      ? []
      : Array.from({ length: Math.ceil(to.length / MAX_OTHERS) }, (_, index) =>
          to.slice(index * MAX_OTHERS, (index + 1) * MAX_OTHERS),
        );
  return useQueries({
    queries: batches.map((batch) => ({
      queryKey: ['distances', customerId, batch],
      staleTime: (query: { state: { data: Roads | undefined } }) =>
        query.state.data?.size === batch.length ? DISTANCES_STALE_TIME : 0,
      queryFn: async (): Promise<Roads> => {
        const { data, response } = await apiClient.GET('/customers/{id}/distances', {
          params: { path: { id: customerId ?? '' }, query: { to: batch } },
        });
        if (!response.ok || data === undefined) {
          throw new Error(`Distances request failed with HTTP ${String(response.status)}`);
        }
        return new Map(
          data.flatMap(({ customerId: other, meters, seconds }) =>
            meters === undefined || seconds === undefined ? [] : [[other, { meters, seconds }] as const],
          ),
        );
      },
    })),
    combine: combineRoads,
  });
}
