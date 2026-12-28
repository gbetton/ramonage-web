import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../api/client';

/** What the administrators say of the company to the visitors and the customers. */
export function useCompany() {
  return useQuery({
    queryKey: ['company'],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/company');
      if (!response.ok || data === undefined) {
        throw new Error(`Company request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
