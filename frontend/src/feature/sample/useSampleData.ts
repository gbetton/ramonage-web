import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type SampleData = components['schemas']['SampleData'];
export type SampleDataRequest = components['schemas']['SampleDataRequest'];
export type SampleDataRun = components['schemas']['SampleDataRun'];

const SAMPLE_DATA_QUERY_KEY = ['sample-data'];

/** How often the page asks again while a generation waits or runs. */
const RUNNING_REFRESH_MS = 3000;

const isUnderway = (run: SampleDataRun) => run.state === 'PENDING' || run.state === 'RUNNING';

/** The departure the sample data is generated around, and the latest generations, kept up to date while one runs. */
export function useSampleData() {
  return useQuery({
    queryKey: SAMPLE_DATA_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/sample-data');
      if (!response.ok || data === undefined) {
        throw new Error(`Sample data request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    refetchInterval: (query) => (query.state.data?.runs.some(isUnderway) === true ? RUNNING_REFRESH_MS : false),
  });
}

/** The primary administrator has no departure on the map. */
export class NoDepartureError extends Error {
  constructor() {
    super('The primary administrator has no departure');
  }
}

export function useGenerateSampleData() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (request: SampleDataRequest) => {
      const { data, response } = await apiClient.POST('/sample-data/runs', { body: request });
      if (response.status === 409) {
        throw new NoDepartureError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Generating sample data failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: SAMPLE_DATA_QUERY_KEY }),
  });
}
