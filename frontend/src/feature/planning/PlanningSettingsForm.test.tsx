import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { PlanningSettingsForm } from './PlanningSettingsForm';
import { defaultPlanningSettings } from './planningFixtures';
import type { PlanningSettings } from './usePlanningSettings';

function renderForm() {
  renderRoutes([{ path: '/', element: <PlanningSettingsForm /> }], '/');
  return screen.getByRole('region', { name: 'Planification' });
}

/** A back end that keeps the planning settings saved, or answers the PUT as given. */
function stubPlanning(put?: () => Response) {
  let saved = defaultPlanningSettings;
  return stubApi({
    'GET /planning-settings': () => Response.json(saved),
    'PUT /planning-settings': async (request) => {
      if (put !== undefined) {
        return put();
      }
      saved = (await request.clone().json()) as PlanningSettings;
      return Response.json(saved);
    },
  });
}

describe('PlanningSettingsForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the distance chosen, and saves the driving time instead', async () => {
    const fetchMock = stubPlanning();
    const card = renderForm();

    const travel = await within(card).findByRole('group', { name: 'Trajet affiché' });
    expect(within(travel).getByRole('radio', { name: 'Distance (km)' })).toBeChecked();
    const submit = within(card).getByRole('button', { name: 'Enregistrer' });
    expect(submit).toBeDisabled();
    await userEvent.click(within(travel).getByRole('radio', { name: 'Temps de trajet (min)' }));
    await userEvent.click(submit);

    expect(await within(card).findByRole('status')).toHaveTextContent('Planification enregistrée.');
    expect(submit).toBeDisabled();
    const put = fetchMock.mock.calls.find(([request]) => request.method === 'PUT')?.[0];
    expect(await put?.json()).toEqual({ travel: 'time' });
  });

  it('tells when the settings could not be saved, and keeps the choice', async () => {
    stubPlanning(() => new Response(null, { status: 500 }));
    const card = renderForm();

    await userEvent.click(await within(card).findByRole('radio', { name: 'Temps de trajet (min)' }));
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(card).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    expect(within(card).getByRole('radio', { name: 'Temps de trajet (min)' })).toBeChecked();
  });

  it('tells when the settings could not be loaded', async () => {
    stubApi({});
    const card = renderForm();

    expect(await within(card).findByRole('alert')).toHaveTextContent(
      "Les réglages de planification n'ont pas pu être chargés. Rechargez la page.",
    );
    expect(screen.queryByRole('radio')).not.toBeInTheDocument();
  });
});
