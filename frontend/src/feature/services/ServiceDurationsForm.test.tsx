import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { ServiceDurationsForm } from './ServiceDurationsForm';
import { minutesOf } from './useServiceDurations';

const defaults = { chimneySweeping: 60, roofCleaning: 120 };

function renderForm(responses: ApiResponses = {}) {
  const fetchMock = stubApi({ 'GET /service-durations': () => Response.json(defaults), ...responses });
  renderRoutes([{ path: '/', element: <ServiceDurationsForm /> }], '/');
  return fetchMock;
}

const LESS = '30 minutes de moins';
const MORE = '30 minutes de plus';
const service = (name: string) => screen.findByRole('group', { name });
const click = async (name: string, step: string) =>
  userEvent.click(within(await service(name)).getByRole('button', { name: step }));

describe('ServiceDurationsForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows how long each service takes', async () => {
    renderForm();

    expect(await service('Ramonage')).toHaveTextContent('1 h');
    expect(await service('Nettoyage de toit')).toHaveTextContent('2 h');
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
  });

  it('goes by half an hour, from 30 minutes to 8 hours', async () => {
    renderForm({ 'GET /service-durations': () => Response.json({ chimneySweeping: 60, roofCleaning: 450 }) });

    await click('Ramonage', LESS);
    expect(await service('Ramonage')).toHaveTextContent('30 min');
    expect(within(await service('Ramonage')).getByRole('button', { name: LESS })).toBeDisabled();

    await click('Nettoyage de toit', MORE);
    expect(await service('Nettoyage de toit')).toHaveTextContent('8 h');
    expect(within(await service('Nettoyage de toit')).getByRole('button', { name: MORE })).toBeDisabled();

    await click('Ramonage', MORE);
    await click('Nettoyage de toit', LESS);
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
  });

  it('saves the durations changed', async () => {
    const sent: unknown[] = [];
    renderForm({
      'PUT /service-durations': async (request) => {
        const body: unknown = await request.json();
        sent.push(body);
        return Response.json(body);
      },
    });

    await click('Nettoyage de toit', MORE);
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Durées enregistrées.');
    expect(sent).toEqual([{ chimneySweeping: 60, roofCleaning: 150 }]);
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
  });

  it('tells when the durations could not be saved', async () => {
    renderForm({ 'PUT /service-durations': () => new Response(null, { status: 500 }) });
    await click('Ramonage', LESS);
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    expect(await service('Ramonage')).toHaveTextContent('30 min');
  });

  it('tells when the durations could not be loaded', async () => {
    renderForm({ 'GET /service-durations': () => new Response(null, { status: 500 }) });

    expect(await screen.findByRole('alert')).toHaveTextContent("Les durées n'ont pas pu être chargées.");
  });
});

describe('minutesOf', () => {
  it('adds the services up', () => {
    expect(minutesOf(defaults, ['roof-cleaning'])).toBe(120);
    expect(minutesOf(defaults, ['chimney-sweeping', 'roof-cleaning'])).toBe(180);
  });
});
