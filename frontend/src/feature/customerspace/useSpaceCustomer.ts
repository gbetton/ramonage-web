import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { useSpaceAnswer } from './useSpaceAnswer';

export type SpaceCustomer = components['schemas']['SpaceCustomer'];

export const SPACE_CUSTOMER_QUERY_KEY = ['space-customer'];

/** The signed-in customer, as their space shows them. */
export function useSpaceCustomer() {
  const answer = useSpaceAnswer();
  return useQuery({
    queryKey: SPACE_CUSTOMER_QUERY_KEY,
    queryFn: () => answer('Customer', apiClient.GET('/customer-space/me')),
    // Never kept for the next customer who signs in on the same browser.
    gcTime: 0,
  });
}
