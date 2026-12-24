import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

type CompanySettings = components['schemas']['CompanySettings'];

const COMPANY_SETTINGS_QUERY_KEY = ['company-settings'];

/** What the public pages say of the company, shared by all the administrators. */
export function useCompanySettings() {
  return useQuery({
    queryKey: COMPANY_SETTINGS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/company-settings');
      if (!response.ok || data === undefined) {
        throw new Error(`Company settings request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useChangeCompanySettings() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (settings: CompanySettings) => {
      const { data, response } = await apiClient.PUT('/company-settings', { body: settings });
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the company settings failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(COMPANY_SETTINGS_QUERY_KEY, saved);
    },
  });
}
