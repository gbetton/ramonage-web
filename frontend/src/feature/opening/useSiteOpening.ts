import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export type SiteOpening = components['schemas']['SiteOpening'];

const SITE_OPENING_QUERY_KEY = ['site-opening'];

/** What is open to the visitors of the instance. */
export function useSiteOpening() {
  return useQuery({
    queryKey: SITE_OPENING_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/site-opening');
      if (!response.ok || data === undefined) {
        throw new Error(`Site opening request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** Only works for the primary administrator. */
export function useChangeSiteOpening() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (opening: SiteOpening) => {
      const { data, response } = await apiClient.PUT('/site-opening', { body: opening });
      if (!response.ok || data === undefined) {
        throw new Error(`Changing the site opening failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(SITE_OPENING_QUERY_KEY, saved);
    },
  });
}
