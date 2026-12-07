import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { LastSyncPill } from './LastSyncPill';
import type { ContactSync } from './useContactSync';

const sync: ContactSync = {
  account: 'ramonage@example.com',
  connected: true,
  connectedBy: 'ramonage@example.com',
  connectedAt: '2026-12-01T09:00:00Z',
  lastSuccessAt: new Date(2026, 11, 4, 10, 42).toISOString(),
  operations: [],
  failingCustomers: [],
};

function renderPill(answer: ContactSync | null) {
  stubApi({
    'GET /contact-sync': () => (answer === null ? new Response(null, { status: 500 }) : Response.json(answer)),
  });
  renderRoutes([{ path: '/', element: <LastSyncPill /> }], '/');
}

describe('LastSyncPill', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it.each([
    [new Date(2026, 11, 4, 18, 0), "Synchronisé aujourd'hui à 10:42"],
    [new Date(2026, 11, 5, 8, 0), 'Synchronisé hier à 10:42'],
    [new Date(2026, 11, 9, 8, 0), 'Synchronisé le 04/12 à 10:42'],
  ])('tells when the customers last reached Google Contacts, on %s', async (now, text) => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(now);
    renderPill(sync);

    const pill = await screen.findByText(text);
    expect(pill).toHaveAttribute('title', 'Dernière synchronisation Google Contacts réussie');
    expect(pill.className).toMatch(/synced/);
  });

  it('is grey before any success', async () => {
    const neverSynced: ContactSync = { ...sync };
    delete neverSynced.lastSuccessAt;
    renderPill(neverSynced);
    expect((await screen.findByText('Pas encore synchronisé')).className).toMatch(/never/);
  });

  it('is grey once the account is not connected any more', async () => {
    renderPill({ ...sync, connected: false });
    expect((await screen.findByText('Pas encore synchronisé')).className).toMatch(/never/);
  });

  it('shows nothing while the synchronization cannot be read', async () => {
    renderPill(null);
    await vi.waitFor(() => {
      expect(vi.mocked(fetch)).toHaveBeenCalled();
    });
    expect(screen.queryByTitle('Dernière synchronisation Google Contacts réussie')).not.toBeInTheDocument();
  });
});
