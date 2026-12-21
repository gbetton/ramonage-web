import { QueryClient, type DefaultOptions } from '@tanstack/react-query';

/**
 * The browser's word on the network is not trusted: a request is always sent, so that a server out of reach is an error
 * to tell, never a wait without an end.
 */
export const QUERY_DEFAULTS = {
  networkMode: 'always',
  refetchOnReconnect: true,
} satisfies DefaultOptions['queries'];

export function createQueryClient() {
  return new QueryClient({ defaultOptions: { queries: QUERY_DEFAULTS } });
}
