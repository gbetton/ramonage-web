import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import type { ServiceKind } from '../../common/services';

export type ServiceDurations = components['schemas']['ServiceDurations'];

const SERVICE_DURATIONS_QUERY_KEY = ['service-durations'];

/** How long the services take together, in minutes. */
export function minutesOf(durations: ServiceDurations, services: readonly ServiceKind[]): number {
  const minutes = { 'chimney-sweeping': durations.chimneySweeping, 'roof-cleaning': durations.roofCleaning };
  return services.reduce((total, kind) => total + minutes[kind], 0);
}

/** How long each service takes, as the administrators set it. */
export function useServiceDurations() {
  return useQuery({
    queryKey: SERVICE_DURATIONS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/service-durations');
      if (!response.ok || data === undefined) {
        throw new Error(`Service durations request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useChangeServiceDurations() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (durations: ServiceDurations) => {
      const { data, response } = await apiClient.PUT('/service-durations', { body: durations });
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the service durations failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(SERVICE_DURATIONS_QUERY_KEY, saved);
    },
  });
}
