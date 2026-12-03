import createClient from 'openapi-fetch';
import type { paths } from './schema';

/** Typed client of the back end API, generated from api/openapi.yaml. */
export const apiClient = createClient<paths>({
  baseUrl: new URL('/api', window.location.origin).toString(),
  // Looks fetch up on each call, so tests can stub it after this module is loaded.
  fetch: (request) => globalThis.fetch(request),
});
