import { useQueryClient } from '@tanstack/react-query';
import { SESSION_QUERY_KEY } from '../auth/useSession';

/** Gives what the API answers to a request of the space, called [what] in the error, or throws when it failed. */
export function useSpaceAnswer() {
  const queryClient = useQueryClient();
  return async <Data>(what: string, request: Promise<{ data?: Data; response: Response }>): Promise<Data> => {
    const { data, response } = await request;
    if (response.status === 401) {
      // The session has ended: once the page learns it, it leads to the sign-in.
      await queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY });
    }
    if (!response.ok || data === undefined) {
      throw new Error(`${what} request failed with HTTP ${String(response.status)}`);
    }
    return data;
  };
}
