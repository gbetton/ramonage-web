import { useMutation } from '@tanstack/react-query';
import { apiClient } from '../../api/client';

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

/** Asks for the link to choose a password; the answer is the same whether the address is a customer's or not. */
export function useRequestLink() {
  return useMutation({
    mutationFn: async (email: string) => {
      await openSession();
      const { response } = await apiClient.POST('/customer-sign-in/link', { body: { email } });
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

/** Saves the password chosen with the token of the link. */
export function useChoosePassword(token: string) {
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
    networkMode: 'always',
  });
}
