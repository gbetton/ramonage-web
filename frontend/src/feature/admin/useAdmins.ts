import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';

export const ADMINS_QUERY_KEY = ['admins'];

/** The administrators of the instance: the primary one first, then the others in the order they were added. */
export function useAdmins() {
  return useQuery({
    queryKey: ADMINS_QUERY_KEY,
    queryFn: async () => {
      const { data, response } = await apiClient.GET('/admins');
      if (!response.ok || data === undefined) {
        throw new Error(`Admins request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

/** Why adding an administrator failed. */
export type AddAdminError = 'invalid' | 'already-admin' | 'failed';

export class AddAdminFailure extends Error {
  constructor(readonly reason: AddAdminError) {
    super(`Adding an admin failed: ${reason}`);
  }
}

export function useAddAdmin() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (admin: { email: string; name?: string }) => {
      const { data, response } = await apiClient.POST('/admins', { body: admin });
      if (response.status === 400) {
        throw new AddAdminFailure('invalid');
      }
      if (response.status === 409) {
        throw new AddAdminFailure('already-admin');
      }
      if (!response.ok || data === undefined) {
        throw new AddAdminFailure('failed');
      }
      return data;
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ADMINS_QUERY_KEY }),
  });
}

type Admin = components['schemas']['Admin'];

/** Changes the name shown for an administrator added in the app; an empty name shows none. */
export function useRenameAdmin() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ email, name }: { email: string; name: string }) => {
      const { data, response } = await apiClient.PATCH('/admins/{email}', {
        params: { path: { email } },
        body: name === '' ? {} : { name },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Renaming an admin failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (renamed) => {
      // Shows the new name at once, without waiting for the list to be loaded again.
      queryClient.setQueryData<Admin[]>(ADMINS_QUERY_KEY, (admins) =>
        admins?.map((admin) => (admin.email === renamed.email ? renamed : admin)),
      );
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ADMINS_QUERY_KEY }),
  });
}

export function useRemoveAdmin() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (email: string) => {
      const { response } = await apiClient.DELETE('/admins/{email}', { params: { path: { email } } });
      // 404: somebody else removed it already, which is what was asked.
      if (!response.ok && response.status !== 404) {
        throw new Error(`Removing an admin failed with HTTP ${String(response.status)}`);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ADMINS_QUERY_KEY }),
  });
}
