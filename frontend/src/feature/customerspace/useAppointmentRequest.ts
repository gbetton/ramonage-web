import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import type { ServiceKind } from '../../common/services';
import { SESSION_QUERY_KEY } from '../auth/useSession';
import { SPACE_CUSTOMER_QUERY_KEY, type SpaceCustomer } from './useSpaceCustomer';

type NewRequest = components['schemas']['SpaceNewAppointmentRequest'];

const FREE_SLOTS_QUERY_KEY = ['space-free-slots'];

/** The days that the customer can ask for, each with its free slots for all the services; none without a service. */
export function useSpaceFreeSlots(services: readonly ServiceKind[]) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: [...FREE_SLOTS_QUERY_KEY, services],
    enabled: services.length > 0,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customer-space/free-slots', {
        params: { query: { services: [...services] } },
      });
      if (response.status === 401) {
        // The session has ended: once the page learns it, it leads to the sign-in.
        await queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY });
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Free slots request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** The slot was taken since the free slots were shown. */
export class SlotTakenError extends Error {
  constructor() {
    super('The slot is not free any more');
    this.name = 'SlotTakenError';
  }
}

/** The request was answered before the customer cancelled it. */
export class RequestAnsweredError extends Error {
  constructor() {
    super('The request is answered');
    this.name = 'RequestAnsweredError';
  }
}

/** Cancels the waiting request: the space then shows none, or the answer that came meanwhile. */
export function useCancelAppointmentRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const { data, response } = await apiClient.DELETE('/customer-space/appointment-request');
      if (response.status === 409) {
        throw new RequestAnsweredError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Cancelling the request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    // The error shows once the space is up to date, with the answer. The session may also have ended.
    onError: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
        queryClient.invalidateQueries({ queryKey: SPACE_CUSTOMER_QUERY_KEY }),
      ]),
  });
}

/** Sends a request: the space then shows it waiting. */
export function useSendAppointmentRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: NewRequest) => {
      const { data, error, response } = await apiClient.POST('/customer-space/appointment-request', { body });
      if (response.status === 409 && error?.code === 'slot_taken') {
        throw new SlotTakenError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Appointment request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    onError: (error) =>
      error instanceof SlotTakenError
        ? // The error shows once the slots are up to date.
          queryClient.invalidateQueries({ queryKey: FREE_SLOTS_QUERY_KEY })
        : // The session may have ended, or another request been sent from elsewhere: the page then leaves.
          Promise.all([
            queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
            queryClient.invalidateQueries({ queryKey: SPACE_CUSTOMER_QUERY_KEY }),
          ]),
  });
}
