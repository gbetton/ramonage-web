import { useQueries, type UseQueryResult } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { Travel } from '../planning/usePlanningSettings';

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

/**
 * Up to how far another appointment is near, in kilometers or minutes as the road shown in the planning settings: the
 * back end then answers at once as far the others beyond it as the crow flies, and measures no road to them.
 */
export interface Within {
  travel: Travel;
  maximum: number;
}

/** The roads known, and the others answered as far without a road. */
interface Answer {
  roads: Roads;
  far: ReadonlySet<string>;
}

/** To turn a maximum in kilometers or minutes into the meters and seconds of a road, here and in the nearness. */
export const METERS_PER_KILOMETER = 1000;
export const SECONDS_PER_MINUTE = 60;

/** The maximum, as the back end takes it. */
function withinQuery(within: Within | undefined) {
  if (within === undefined) {
    return {};
  }
  return within.travel === 'distance'
    ? { withinMeters: Math.round(within.maximum * METERS_PER_KILOMETER) }
    : { withinSeconds: Math.round(within.maximum * SECONDS_PER_MINUTE) };
}

/** The roads of every request, as one: known once every request is answered. */
function combineRoads(results: UseQueryResult<Answer>[]) {
  const isSuccess = results.length > 0 && results.every((result) => result.isSuccess);
  return {
    data: isSuccess ? new Map(results.flatMap((result) => [...result.data.roads])) : undefined,
    isSuccess,
    isLoading: results.some((result) => result.isLoading),
    isFetching: results.some((result) => result.isFetching),
  };
}

/**
 * The query of the roads from the customer to a batch of others, the others beyond [within] answered as far.
 * Fresh for a while once every road is known or far.
 */
function distancesQuery(customerId: string, batch: readonly string[], within: Within | undefined) {
  return {
    queryKey: ['distances', customerId, batch, within ?? 'exact'],
    staleTime: (query: { state: { data: Answer | undefined } }) =>
      query.state.data !== undefined && query.state.data.roads.size + query.state.data.far.size === batch.length
        ? DISTANCES_STALE_TIME
        : 0,
    queryFn: async (): Promise<Answer> => {
      const { data, response } = await apiClient.GET('/customers/{id}/distances', {
        params: { path: { id: customerId }, query: { to: [...batch], ...withinQuery(within) } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Distances request failed with HTTP ${String(response.status)}`);
      }
      return {
        roads: new Map(
          data.flatMap(({ customerId: other, meters, seconds }) =>
            meters === undefined || seconds === undefined ? [] : [[other, { meters, seconds }] as const],
          ),
        ),
        far: new Set(data.filter((distance) => distance.far === true).map((distance) => distance.customerId)),
      };
    },
  };
}

/** The others split in batches of [size], in their order. */
function batchesOf(others: readonly string[], size: number): string[][] {
  return Array.from({ length: Math.ceil(others.length / size) }, (_, index) =>
    others.slice(index * size, (index + 1) * size),
  );
}

/**
 * The road by car from the customer to each of the others whose road is known, asked 50 at a time. Nothing is asked
 * without a customer, nor without others. With [within], the others beyond it have no road: they are far.
 */
export function useDistances(customerId: string | undefined, others: readonly string[], within?: Within) {
  const to = [...new Set(others)].filter((other) => other !== customerId).sort();
  return useQueries({
    queries:
      customerId === undefined
        ? []
        : batchesOf(to, MAX_OTHERS).map((batch) => distancesQuery(customerId, batch, within)),
    combine: combineRoads,
  });
}

/** The roads known so far, asked in order, and the others whose road is settled: known, missing or failed. */
export interface RoadsInOrder {
  roads: Roads;
  settled: ReadonlySet<string>;
}

/**
 * The roads from the customer to the first [batchCount] batches of [size] others, in their order: asking one more
 * batch once these are settled, the roads come in as they are measured, the first ones first. The others beyond
 * [within] are settled without a road: they are far.
 */
export function useDistancesInOrder(
  customerId: string | undefined,
  others: readonly string[],
  size: number,
  batchCount: number,
  within: Within,
): RoadsInOrder {
  const batches = customerId === undefined ? [] : batchesOf(others, size).slice(0, batchCount);
  return useQueries({
    queries: batches.map((batch) => distancesQuery(customerId ?? '', batch, within)),
    combine: (results) => {
      const roads: Roads = new Map();
      const settled = new Set<string>();
      // A batch counts only once those before it are settled, as it is asked only then.
      for (const [index, result] of results.entries()) {
        if (result.isPending) {
          break;
        }
        result.data?.roads.forEach((road, other) => roads.set(other, road));
        batches[index]?.forEach((other) => settled.add(other));
      }
      return { roads, settled };
    },
  });
}
