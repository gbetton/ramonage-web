import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { RouteSettingsForm } from './RouteSettingsForm';

function renderForm() {
  renderRoutes([{ path: '/', element: <RouteSettingsForm /> }], '/');
  return screen.getByRole('region', { name: 'Tournée' });
}

describe('RouteSettingsForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('saves the departure address of the administrator', async () => {
    const fetchMock = stubApi({
      'GET /route-settings': () => Response.json({}),
      'GET /addresses': () => Response.json([]),
      'PUT /route-settings': async (request) => Response.json(await request.clone().json()),
    });
    const card = renderForm();

    const field = await within(card).findByRole('combobox', { name: 'Adresse de départ et de retour' });
    const submit = within(card).getByRole('button', { name: 'Enregistrer' });
    expect(submit).toBeDisabled();
    await userEvent.type(field, ' 20 Rue de la Paix 74000 Annecy ');
    await userEvent.click(submit);

    expect(await within(card).findByRole('status')).toHaveTextContent('Adresse de départ enregistrée.');
    expect(field).toHaveValue('20 Rue de la Paix 74000 Annecy');
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.method === 'PUT')?.[0];
    expect(await request?.json()).toEqual({ departureAddress: '20 Rue de la Paix 74000 Annecy' });
  });

  it('forgets the address emptied', async () => {
    const fetchMock = stubApi({
      'GET /route-settings': () => Response.json({ departureAddress: '20 Rue de la Paix 74000 Annecy' }),
      'PUT /route-settings': () => Response.json({}),
    });
    const card = renderForm();

    const field = await within(card).findByRole('combobox', { name: 'Adresse de départ et de retour' });
    expect(field).toHaveValue('20 Rue de la Paix 74000 Annecy');
    await userEvent.clear(field);
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));

    await within(card).findByRole('status');
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.method === 'PUT')?.[0];
    expect(await request?.json()).toEqual({});
  });

  it('tells when the address service does not answer, or the address could not be saved', async () => {
    let status = 503;
    stubApi({
      'GET /route-settings': () => Response.json({}),
      'GET /addresses': () => Response.json([]),
      'PUT /route-settings': () => new Response(null, { status }),
    });
    const card = renderForm();

    await userEvent.type(await within(card).findByRole('combobox'), 'Annecy');
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));
    expect(await within(card).findByRole('alert')).toHaveTextContent("Le service d'adresses ne répond pas");

    status = 500;
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));
    expect(await within(card).findByText("L'enregistrement n'a pas abouti. Réessayez.")).toBeInTheDocument();
  });

  it('tells when the settings could not be loaded', async () => {
    stubApi({});
    const card = renderForm();

    expect(await within(card).findByRole('alert')).toHaveTextContent('Les réglages de tournée n');
  });
});
