import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider, type RouteObject } from 'react-router';
import { vi } from 'vitest';
import { QUERY_DEFAULTS } from '../api/queryClient';

/** Fake back end answers, by "METHOD /path" of the API (without /api); any other request gets a 404. */
export type ApiResponses = Record<string, (request: Request) => Response | Promise<Response>>;

/** Replaces fetch with the given answers and returns the mock, to check the requests sent. */
export function stubApi(responses: ApiResponses) {
  const fetchMock = vi.fn((request: Request) => {
    const path = new URL(request.url).pathname.replace(/^\/api/, '');
    const respond = responses[`${request.method} ${path}`];
    return Promise.resolve(respond === undefined ? new Response(null, { status: 404 }) : respond(request));
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

/** Renders routes at the given URL, with a fresh query client that does not retry. */
export function renderRoutes(routes: RouteObject[], url: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { ...QUERY_DEFAULTS, retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [url] });
  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

export const signedInAdmin = { email: 'admin@example.com', name: 'Alex Bernard' };
/** An answer that never comes, as while the server wakes up. */
export const noAnswer = () => new Promise<Response>(() => undefined);
export const notSignedIn = () => new Response(null, { status: 401 });
/** What the routes of the administrators answer to a signed-in customer. */
export const signedInAsCustomer = () => new Response(null, { status: 403 });
