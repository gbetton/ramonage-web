import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** Reads a cookie of this origin, or returns undefined. */
function readCookie(name: string): string | undefined {
  const prefix = `${name}=`;
  const cookie = document.cookie.split('; ').find((entry) => entry.startsWith(prefix));
  return cookie === undefined ? undefined : decodeURIComponent(cookie.slice(prefix.length));
}

/** Sends back the CSRF token that the back end puts in the XSRF-TOKEN cookie, on every request that changes data. */
export const csrfMiddleware: Middleware = {
  onRequest({ request }) {
    const token = readCookie('XSRF-TOKEN');
    if (!SAFE_METHODS.has(request.method) && token !== undefined) {
      request.headers.set('X-XSRF-TOKEN', token);
    }
    return request;
  },
};

/** Typed client of the back end API, generated from api/openapi.yaml. */
export const apiClient = createClient<paths>({
  baseUrl: new URL('/api', window.location.origin).toString(),
  // Looks fetch up on each call, so tests can stub it after this module is loaded.
  fetch: (request) => globalThis.fetch(request),
});

apiClient.use(csrfMiddleware);
