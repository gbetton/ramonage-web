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

/** Too many phone numbers were tried by the customer or from here: it works again within an hour. */
export class TooManySpacePhonesError extends Error {
  constructor() {
    super('Too many changes of the phone number');
    this.name = 'TooManySpacePhonesError';
  }
}

/** The address cannot be changed, nor the account deleted: the customer has an appointment planned. */
export class SpaceAppointmentPlannedError extends Error {
  constructor() {
    super('The customer has an appointment planned');
    this.name = 'SpaceAppointmentPlannedError';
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
      if (!response.ok || data === undefined) {
        throw new Error(`Customer change failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    onError: (error) =>
      queryClient.invalidateQueries({
        queryKey:
          error instanceof SpaceAppointmentPlannedError
            ? // Planned meanwhile: waits for the appointment, so that the form tells which one.
              SPACE_CUSTOMER_QUERY_KEY
            : // The session may have ended meanwhile: once the page learns it, it leads to the sign-in.
              SESSION_QUERY_KEY,
      }),
  });
}

export function useSaveContactDetails() {
  return useSaveSpaceCustomer(async (body: ContactDetails) => {
    const answer = await apiClient.PUT('/customer-space/contact-details', { body });
    if (answer.error?.code === 'phone_used') {
      throw new SpacePhoneUsedError();
    }
    if (answer.error?.code === 'appointment_planned') {
      throw new SpaceAppointmentPlannedError();
    }
    if (answer.response.status === 429) {
      throw new TooManySpacePhonesError();
    }
    return answer;
  });
}

export function useSaveInstallation() {
  return useSaveSpaceCustomer((body: Installation) => apiClient.PUT('/customer-space/installation', { body }));
}
