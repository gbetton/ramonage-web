import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import { SESSION_QUERY_KEY, type Session } from '../auth/useSession';

/** The address or the password is wrong: the back end does not tell which. */
export class WrongCredentialsError extends Error {}

/** Too many attempts were made from here or for this address: it works again within an hour. */
export class TooManyAttemptsError extends Error {}

/** Too many links were asked for from here or for this address: it works again within an hour. */
export class TooManyLinksError extends Error {}

/** The link to choose a password was already used, or is too old. */
export class LinkNotValidError extends Error {}

/**
 * Opens a session, whose token the next request must send back (see the CSRF middleware of the API client): only now,
 * so that a mere visit writes nothing to the database.
 */
async function openSession() {
  const { response } = await apiClient.GET('/instance');
  if (!response.ok) {
    throw new Error(`Instance request failed with HTTP ${String(response.status)}`);
  }
}

/** Signs in a customer: the pages then know it from the session. */
export function useSignInCustomer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (credentials: { email: string; password: string }) => {
      await openSession();
      const { response } = await apiClient.POST('/customer-sign-in', { body: credentials });
      if (response.status === 401) {
        throw new WrongCredentialsError('Wrong address or password');
      }
      if (response.status === 429) {
        throw new TooManyAttemptsError('Too many attempts to sign in');
      }
      if (!response.ok) {
        throw new Error(`Signing in failed with HTTP ${String(response.status)}`);
      }
    },
    onSuccess: () => {
      queryClient.setQueryData<Session>(
        SESSION_QUERY_KEY,
        (session) => session && { ...session, signedInAs: 'customer' },
      );
    },
    networkMode: 'always',
  });
}

/**
 * Asks for the link to choose a password, the first one or in place of a forgotten one; the answer is the same whether
 * the address is a customer's or not.
 */
export function useRequestLink() {
  return useMutation({
    mutationFn: async (request: { email: string; forgotten: boolean }) => {
      await openSession();
      const { response } = await apiClient.POST('/customer-sign-in/link', { body: request });
      if (response.status === 429) {
        throw new TooManyLinksError('Too many links asked for');
      }
      if (!response.ok) {
        throw new Error(`Asking for a link failed with HTTP ${String(response.status)}`);
      }
    },
    // Without a network, it fails at once and says so, rather than wait for it without a word.
    networkMode: 'always',
  });
}

/** Saves the password chosen with the token of the link. The back end then signs the customer out everywhere. */
export function useChoosePassword(token: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (password: string) => {
      await openSession();
      const { response } = await apiClient.POST('/customer-sign-in/password', { body: { token, password } });
      if (response.status === 410) {
        throw new LinkNotValidError('The link is not valid any more');
      }
      if (!response.ok) {
        throw new Error(`Choosing a password failed with HTTP ${String(response.status)}`);
      }
    },
    // Else the sign-in would lead a customer who was signed in here to their space, now closed to them.
    onSuccess: () => {
      queryClient.setQueryData<Session>(SESSION_QUERY_KEY, (session) =>
        session?.signedInAs === 'customer' ? { ...session, signedInAs: 'nobody' } : session,
      );
    },
    networkMode: 'always',
  });
}
