import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { StatusBanner } from './StatusBanner';

function renderWithQueryClient() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <StatusBanner />
    </QueryClientProvider>,
  );
}

describe('StatusBanner', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the version when the server answers', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.resolve(Response.json({ status: 'UP', version: '1.2.3' }))),
    );
    renderWithQueryClient();
    expect(await screen.findByText('Serveur disponible (version 1.2.3)')).toBeInTheDocument();
  });

  it('shows an error when the server does not answer', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.resolve(new Response(null, { status: 503 }))),
    );
    renderWithQueryClient();
    expect(await screen.findByRole('alert')).toHaveTextContent('Le serveur ne répond pas.');
  });
});
