import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { apiClient } from '../../api/client';
import { SESSION_QUERY_KEY } from '../auth/useSession';
import type { AccountDeletedState } from './AccountDeletedPage';
import { ACCOUNT_DELETED_PATH } from './customerSpacePaths';
import { SpaceAppointmentPlannedError } from './useSaveSpaceCustomer';
import { SPACE_CUSTOMER_QUERY_KEY } from './useSpaceCustomer';

/** Deletes the account of the signed-in customer, with all that is known of them, then leaves their space. */
export function useDeleteAccount() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  return useMutation({
    mutationFn: async () => {
      const { response } = await apiClient.DELETE('/customer-space/account');
      if (response.status === 409) {
        throw new SpaceAppointmentPlannedError();
      }
      if (!response.ok) {
        throw new Error(`Deleting the account failed with HTTP ${String(response.status)}`);
      }
    },
    // The session is asked again by the page that opens: known to be over here, it would lead to the sign-in first.
    onSuccess: () =>
      navigate(ACCOUNT_DELETED_PATH, { replace: true, state: { deleted: true } satisfies AccountDeletedState }),
    onError: (error) =>
      queryClient.invalidateQueries({
        queryKey:
          error instanceof SpaceAppointmentPlannedError
            ? // Planned meanwhile: waits for the appointment, so that the card tells which one.
              SPACE_CUSTOMER_QUERY_KEY
            : // The session may have ended by itself meanwhile: the page then learns it.
              SESSION_QUERY_KEY,
      }),
  });
}
