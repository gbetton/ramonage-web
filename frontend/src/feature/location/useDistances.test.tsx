import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi } from '../../test/api';
import { useDistances } from './useDistances';

/** Opens the distances twice, as two openings of the form would, with the same cache. */
async function openTwice() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const first = renderHook(() => useDistances('c1', ['c2', 'c3', 'c1']), { wrapper });
  await waitFor(() => {
    expect(first.result.current.isSuccess).toBe(true);
  });
  first.unmount();
  const second = renderHook(() => useDistances('c1', ['c3', 'c2']), { wrapper });
  await waitFor(() => {
    expect(second.result.current.isFetching).toBe(false);
  });
  return second.result.current.data;
}

describe('useDistances', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('keeps the roads when they are all known', async () => {
    const fetchMock = stubApi({
      'GET /customers/c1/distances': () =>
        Response.json([
          { customerId: 'c2', meters: 9363, seconds: 1724 },
          { customerId: 'c3', meters: 300, seconds: 60 },
        ]),
    });

    expect(await openTwice()).toEqual(
      new Map([
        ['c2', { meters: 9363, seconds: 1724 }],
        ['c3', { meters: 300, seconds: 60 }],
      ]),
    );
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('asks again when a road is missing, such as to an address not located yet', async () => {
    const fetchMock = stubApi({
      'GET /customers/c1/distances': () => Response.json([{ customerId: 'c2', meters: 9363 }, { customerId: 'c3' }]),
    });

    await openTwice();

    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});
