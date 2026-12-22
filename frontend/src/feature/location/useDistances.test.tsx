import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi } from '../../test/api';
import { useDistances, type Within } from './useDistances';

/** A wrapper around the hooks, with a cache of its own shared by all they render. */
function cacheWrapper() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
}

/** Opens the distances twice, as two openings of the form would, with the same cache. */
async function openTwice() {
  const wrapper = cacheWrapper();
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

  it('asks the roads 50 customers at a time, and gives them all', async () => {
    const others = Array.from({ length: 120 }, (_, index) => `c${String(index + 2).padStart(3, '0')}`);
    const fetchMock = stubApi({
      'GET /customers/c1/distances': (request) =>
        Response.json(
          new URL(request.url).searchParams
            .getAll('to')
            .map((other) => ({ customerId: other, meters: 500, seconds: 60 })),
        ),
    });
    const wrapper = cacheWrapper();

    const { result } = renderHook(() => useDistances('c1', others), { wrapper });

    await waitFor(() => {
      expect(result.current.isSuccess).toBe(true);
    });
    expect(result.current.data?.size).toBe(120);
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams.getAll('to').length)).toEqual([
      50, 50, 20,
    ]);
  });

  it('asks the roads within a maximum, in meters or in seconds, and keeps the others answered as far', async () => {
    const fetchMock = stubApi({
      'GET /customers/c1/distances': () =>
        Response.json([
          { customerId: 'c2', meters: 9363, seconds: 1724 },
          { customerId: 'c3', far: true },
        ]),
    });
    const wrapper = cacheWrapper();
    const open = async (within: Within) => {
      const { result, unmount } = renderHook(() => useDistances('c1', ['c2', 'c3'], within), { wrapper });
      await waitFor(() => {
        expect(result.current.isSuccess).toBe(true);
      });
      unmount();
      return result.current.data;
    };

    expect(await open({ travel: 'distance', maximum: 12.5 })).toEqual(
      new Map([['c2', { meters: 9363, seconds: 1724 }]]),
    );
    await open({ travel: 'distance', maximum: 12.5 });
    await open({ travel: 'time', maximum: 20 });

    const asked = fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams);
    // The road far is known too: the second opening asks nothing.
    expect(asked).toHaveLength(2);
    expect(asked[0]?.get('withinMeters')).toBe('12500');
    expect(asked[1]?.get('withinSeconds')).toBe('1200');
  });

  it('asks again when a road is missing, such as to an address not located yet', async () => {
    const fetchMock = stubApi({
      'GET /customers/c1/distances': () => Response.json([{ customerId: 'c2', meters: 9363 }, { customerId: 'c3' }]),
    });

    await openTwice();

    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});
