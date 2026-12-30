import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { SESSION_QUERY_KEY } from '../auth/useSession';
import { SPACE_CUSTOMER_QUERY_KEY, type SpaceCustomer } from './useSpaceCustomer';

export type ContactDetails = components['schemas']['SpaceContactDetails'];
export type Installation = components['schemas']['SpaceInstallation'];

/** The phone number is already the one of another customer: the API does not tell whose. */
export class SpacePhoneUsedError extends Error {
  constructor() {
    super('The phone number is already the one of another customer');
    this.name = 'SpacePhoneUsedError';
  }
}

/** Changes a part of the signed-in customer's record: their space then shows what the API answers. */
function useSaveSpaceCustomer<T>(send: (part: T) => Promise<{ data?: SpaceCustomer; response: Response }>) {
  const queryClient = useQueryClient();
  return useMutation({
    // One card after the other: each answer holds the whole customer, and the last one must be the most recent.
    scope: { id: 'space-customer' },
    mutationFn: async (part: T) => {
      const { data, response } = await send(part);
      // Of the contact details only: nothing else is compared with the other customers.
      if (response.status === 409) {
        throw new SpacePhoneUsedError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Customer change failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    // The session may have ended meanwhile: once the page learns it, it leads to the sign-in.
    onError: () => queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
  });
}

export function useSaveContactDetails() {
  return useSaveSpaceCustomer((body: ContactDetails) => apiClient.PUT('/customer-space/contact-details', { body }));
}

export function useSaveInstallation() {
  return useSaveSpaceCustomer((body: Installation) => apiClient.PUT('/customer-space/installation', { body }));
}
