import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { SampleDataPage } from './SampleDataPage';
import type { SampleData, SampleDataRun } from './useSampleData';

const doneRun: SampleDataRun = {
  id: '6b1f3c1e-1d3a-4c55-9d8e-0a1b2c3d4e5f',
  customerCount: 50,
  maxKilometers: 60,
  withAppointments: true,
  days: 60,
  requestedAt: '2026-12-15T15:12:00Z',
  requestedBy: 'admin@example.com',
  state: 'DONE',
  customersAdded: 50,
  appointmentsAdded: 48,
  callbackRequestsToHandle: 5,
  callbackRequestsHandled: 10,
  callbackRequestsAdded: 12,
};

const failedRun: SampleDataRun = {
  ...doneRun,
  id: '7c2f3c1e-1d3a-4c55-9d8e-0a1b2c3d4e5f',
  customerCount: 0,
  days: 14,
  requestedAt: '2026-12-16T10:02:00Z',
  state: 'FAILED',
  customersAdded: 0,
  appointmentsAdded: 0,
  callbackRequestsToHandle: 0,
  callbackRequestsHandled: 0,
  callbackRequestsAdded: 0,
  failure: 'NO_DEPARTURE',
};

function renderPage(data: SampleData, post?: (request: Request) => Response | Promise<Response>) {
  const fetchMock = stubApi({
    'GET /sample-data': () => Response.json(data),
    'POST /sample-data/runs': post ?? (() => Response.json({ ...doneRun, state: 'PENDING' }, { status: 202 })),
  });
  renderRoutes([{ path: '/', element: <SampleDataPage /> }], '/');
  return fetchMock;
}

describe('SampleDataPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('names the departure and lists the latest generations, with what they added', async () => {
    renderPage({ departure: '20 Rue de la Paix 74000 Annecy', runs: [failedRun, doneRun] });

    expect(await screen.findByText(/Autour de 20 Rue de la Paix 74000 Annecy/)).toBeInTheDocument();
    const runs = within(screen.getByRole('region', { name: 'Dernières générations' })).getAllByRole('listitem');
    expect(runs).toHaveLength(2);
    expect(runs[0]).toHaveTextContent('Rendez-vous des clients existants sur 14 jours');
    // In French, 0 takes the singular like 1.
    expect(runs[0]).toHaveTextContent('Ajoutés : 0 client, 0 rendez-vous');
    expect(runs[0]).not.toHaveTextContent('demande');
    expect(runs[0]).toHaveTextContent("pas d'adresse de départ");
    expect(runs[0]).toHaveTextContent('Échec');
    expect(runs[1]).toHaveTextContent('50 clients, 60 km, rendez-vous sur 60 jours, 15 demandes de rappel');
    expect(runs[1]).toHaveTextContent('Ajoutés : 50 clients, 48 rendez-vous, 12 demandes');
    expect(runs[1]).toHaveTextContent('Terminé');
  });

  it('lists a generation of callback requests alone', async () => {
    renderPage({ runs: [{ ...doneRun, customerCount: 0, withAppointments: false, callbackRequestsHandled: 0 }] });

    const run = await screen.findByRole('listitem');
    expect(run).toHaveTextContent('5 demandes de rappel');
    expect(run).not.toHaveTextContent('existants');
  });

  it('starts a generation with the values typed', async () => {
    const fetchMock = renderPage({ departure: '20 Rue de la Paix 74000 Annecy', runs: [] });

    // Greyed out until the departure is known.
    await screen.findByText(/Autour de/);
    const count = screen.getByRole('textbox', { name: 'Nombre de clients' });
    await userEvent.clear(count);
    await userEvent.type(count, '12');
    await userEvent.clear(screen.getByRole('textbox', { name: "Distance maximale à vol d'oiseau (km)" }));
    await userEvent.type(screen.getByRole('textbox', { name: "Distance maximale à vol d'oiseau (km)" }), '15');
    await userEvent.clear(screen.getByRole('textbox', { name: 'Demandes à traiter' }));
    await userEvent.type(screen.getByRole('textbox', { name: 'Demandes à traiter' }), '7');
    await userEvent.click(screen.getByRole('button', { name: 'Générer' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Génération lancée');
    const post = fetchMock.mock.calls.map(([request]) => request).find((request) => request.method === 'POST');
    expect(await post?.json()).toEqual({
      customerCount: 12,
      maxKilometers: 15,
      withAppointments: true,
      days: 60,
      callbackRequestsToHandle: 7,
      callbackRequestsHandled: 10,
    });
  });

  it('greys out the form and says why without a departure', async () => {
    renderPage({ runs: [] });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "L'administrateur principal n'a pas d'adresse de départ",
    );
    expect(screen.getByRole('link', { name: /La renseigner/ })).toHaveAttribute('href', '/administrateurs');
    expect(screen.getByRole('textbox', { name: 'Nombre de clients' })).toBeDisabled();
    expect(screen.getByRole('checkbox', { name: 'Ajouter des rendez-vous' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Générer' })).toBeDisabled();
  });

  it('refuses values out of their limits, and nothing to generate', async () => {
    renderPage({ departure: '20 Rue de la Paix 74000 Annecy', runs: [] });

    // Greyed out until the departure is known.
    await screen.findByText(/Autour de/);
    const count = screen.getByRole('textbox', { name: 'Nombre de clients' });
    await userEvent.clear(count);
    await userEvent.type(count, '201');
    expect(count).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByRole('button', { name: 'Générer' })).toBeDisabled();

    await userEvent.clear(count);
    await userEvent.type(count, '0');
    await userEvent.click(screen.getByRole('checkbox', { name: 'Ajouter des rendez-vous' }));
    expect(screen.getByRole('textbox', { name: "Rendez-vous jusqu'à (jours après aujourd'hui)" })).toBeDisabled();
    // The callback requests can be generated alone.
    expect(screen.getByRole('button', { name: 'Générer' })).toBeEnabled();

    const handled = screen.getByRole('textbox', { name: 'Demandes déjà traitées' });
    await userEvent.clear(handled);
    await userEvent.type(handled, '51');
    expect(handled).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByRole('button', { name: 'Générer' })).toBeDisabled();

    for (const name of ['Demandes déjà traitées', 'Demandes à traiter']) {
      await userEvent.clear(screen.getByRole('textbox', { name }));
      await userEvent.type(screen.getByRole('textbox', { name }), '0');
    }
    expect(screen.getByRole('alert')).toHaveTextContent('rien à générer');
    expect(screen.getByRole('button', { name: 'Générer' })).toBeDisabled();
  });

  it('says so when the departure was removed meanwhile', async () => {
    renderPage({ departure: '20 Rue de la Paix 74000 Annecy', runs: [] }, () => new Response(null, { status: 409 }));

    await screen.findByText(/Autour de/);
    await userEvent.click(screen.getByRole('button', { name: 'Générer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("n'a pas d'adresse de départ");
  });
});
