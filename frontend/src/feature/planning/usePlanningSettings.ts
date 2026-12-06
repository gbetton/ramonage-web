import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type PlanningSettings = components['schemas']['PlanningSettings'];
export type Travel = PlanningSettings['travel'];

export const PLANNING_SETTINGS_QUERY_KEY = ['planning-settings'];

/** How the appointments are planned: whether the road to the other appointments shows a distance or a time. */
export function usePlanningSettings() {
  return useQuery({
    queryKey: PLANNING_SETTINGS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/planning-settings');
      if (!response.ok || data === undefined) {
        throw new Error(`Planning settings request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useChangePlanningSettings() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (settings: PlanningSettings) => {
      const { data, response } = await apiClient.PUT('/planning-settings', { body: settings });
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the planning settings failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(PLANNING_SETTINGS_QUERY_KEY, saved);
    },
  });
}
