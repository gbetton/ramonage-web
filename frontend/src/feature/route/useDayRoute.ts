import { useQuery } from '@tanstack/react-query';
import { nowInFrance } from '../../common/franceTime';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { addDays, toIsoDate, toOffsetDateTime } from '../appointment/week';

export type DayRoute = components['schemas']['DayRoute'];
export type RouteStop = components['schemas']['RouteStop'];
export type Location = components['schemas']['Location'];

export const DAY_ROUTE_QUERY_KEY = ['day-route'];

/** The route of the day: from the departure of the administrator signed in, to the customers of the day, and back. */
export function useDayRoute(day: Date | null) {
  return useQuery({
    queryKey: [...DAY_ROUTE_QUERY_KEY, day === null ? '' : toIsoDate(day)],
    enabled: day !== null,
    queryFn: async () => {
      const start = day ?? nowInFrance();
      const { data, response } = await apiClient.GET('/day-route', {
        params: { query: { from: toOffsetDateTime(start), to: toOffsetDateTime(addDays(start, 1)) } },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Day route request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
