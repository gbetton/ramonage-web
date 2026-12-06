import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { DAY_ROUTE_QUERY_KEY } from './useDayRoute';

export type RouteSettings = components['schemas']['RouteSettings'];

export const ROUTE_SETTINGS_QUERY_KEY = ['route-settings'];

/** The geocoding service did not answer: nothing was saved. */
export class AddressServiceUnavailableError extends Error {}

/** Where the day routes of the administrator signed in start and end. */
export function useRouteSettings() {
  return useQuery({
    queryKey: ROUTE_SETTINGS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/route-settings');
      if (!response.ok || data === undefined) {
        throw new Error(`Route settings request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useChangeRouteSettings() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (settings: RouteSettings) => {
      const { data, response } = await apiClient.PUT('/route-settings', { body: settings });
      if (response.status === 503) {
        throw new AddressServiceUnavailableError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the route settings failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(ROUTE_SETTINGS_QUERY_KEY, saved);
      // The routes start somewhere else now.
      void queryClient.invalidateQueries({ queryKey: DAY_ROUTE_QUERY_KEY });
    },
  });
}
