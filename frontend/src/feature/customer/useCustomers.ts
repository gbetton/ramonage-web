import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { APPOINTMENTS_QUERY_KEY } from '../appointment/useAppointments';

export type Customer = components['schemas']['Customer'];
export type CustomerDetails = components['schemas']['CustomerDetails'];
export type CustomerPage = components['schemas']['CustomerPage'];
export type CustomerName = components['schemas']['CustomerName'];
type CustomerConflict = components['schemas']['CustomerConflict'];

export const CUSTOMERS_QUERY_KEY = ['customers'];

/** What to ask besides the search: only the customers who share an e-mail address, or nothing until it is wanted. */
interface CustomerPageOptions {
  sharedEmail?: boolean;
  enabled?: boolean;
}

/**
 * The page [page] of the customers, from 1, that match [search], with how many there are; the previous page stays
 * shown while the next one loads.
 */
export function useCustomerPage(
  page: number,
  search: string,
  { sharedEmail = false, enabled = true }: CustomerPageOptions = {},
) {
  const wanted = search.trim();
  return useQuery({
    queryKey: [...CUSTOMERS_QUERY_KEY, 'page', page, wanted, sharedEmail],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/page', {
        params: {
          query: { page, ...(wanted === '' ? {} : { search: wanted }), ...(sharedEmail ? { sharedEmail } : {}) },
        },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Customer page request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    placeholderData: keepPreviousData,
    enabled,
  });
}

/** The customer [id], null once it is gone; not asked without an id. */
export function useCustomer(id: string | undefined) {
  return useQuery({
    queryKey: [...CUSTOMERS_QUERY_KEY, 'one', id],
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/customers/{id}', {
        params: { path: { id: id ?? '' } },
      });
      if (response.status === 404) {
        return null;
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Customer request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    enabled: id !== undefined,
  });
}

/** The e-mail address is already the one of another customer. */
export class EmailUsedError extends Error {
  constructor() {
    super('The e-mail address is already the one of another customer');
    this.name = 'EmailUsedError';
  }
}

/** The phone number is already the one of another customer: the [holder]. */
export class PhoneUsedError extends Error {
  readonly holder: CustomerName;

  constructor(holder: CustomerName) {
    super('The phone number is already the one of another customer');
    this.name = 'PhoneUsedError';
    this.holder = holder;
  }
}

/** The address cannot be changed: the customer has an appointment planned. */
export class AppointmentPlannedError extends Error {
  constructor() {
    super('The address cannot be changed while an appointment is planned');
    this.name = 'AppointmentPlannedError';
  }
}

/** Throws when the back end refused a customer for what is already stored, from the [error] it answered with. */
export function throwIfRefused(error: CustomerConflict | undefined) {
  if (error?.code === 'phone_used' && error.customer !== undefined) {
    throw new PhoneUsedError(error.customer);
  }
  if (error?.code === 'email_used') {
    throw new EmailUsedError();
  }
  if (error?.code === 'appointment_planned') {
    throw new AppointmentPlannedError();
  }
}

/** Changes the customer [id], or adds one without an id, and returns it once the list is up to date. */
export function useSaveCustomer(id: string | undefined) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (details: CustomerDetails) => {
      const { data, error, response } =
        id === undefined
          ? await apiClient.POST('/customers', { body: details })
          : await apiClient.PUT('/customers/{id}', { params: { path: { id } }, body: details });
      throwIfRefused(error);
      if (!response.ok || data === undefined) {
        throw new Error(`Saving a customer failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    // Waits for the new list, so that the customer is there once the form closes.
    onSuccess: () => queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
    // An appointment planned meanwhile: waits for it, so that the form tells which one.
    onError: (error) =>
      error instanceof AppointmentPlannedError
        ? queryClient.invalidateQueries({ queryKey: APPOINTMENTS_QUERY_KEY })
        : undefined,
  });
}

export function useDeleteCustomer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      const { response } = await apiClient.DELETE('/customers/{id}', { params: { path: { id } } });
      // 404: somebody else deleted it already, which is what was asked.
      if (!response.ok && response.status !== 404) {
        throw new Error(`Deleting a customer failed with HTTP ${String(response.status)}`);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: CUSTOMERS_QUERY_KEY }),
  });
}
