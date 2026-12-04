import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { InstanceBadge } from './InstanceBadge';

function renderBadge(instanceId: string) {
  vi.stubGlobal(
    'fetch',
    vi.fn(() => Promise.resolve(Response.json({ id: instanceId }))),
  );
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <InstanceBadge />
    </QueryClientProvider>,
  );
}

describe('InstanceBadge', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('identifies the test instance', async () => {
    renderBadge('test');
    expect(await screen.findByText('Instance test')).toBeInTheDocument();
  });

  it('identifies the production instance', async () => {
    renderBadge('production');
    expect(await screen.findByText('Instance production')).toBeInTheDocument();
  });
});
