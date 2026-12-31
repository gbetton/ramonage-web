import { fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { PlanningSettingsForm } from './PlanningSettingsForm';
import { defaultCustomerNearness, defaultPlanningSettings } from './planningFixtures';
import type { CustomerNearness } from './useCustomerNearness';
import type { PlanningSettings } from './usePlanningSettings';

function renderForm() {
  renderRoutes([{ path: '/', element: <PlanningSettingsForm /> }], '/');
  return screen.getByRole('region', { name: 'Planification' });
}

/** A back end that keeps the planning settings saved, or answers the PUT as given. */
function stubPlanning(put?: () => Response) {
  let saved = defaultPlanningSettings;
  let nearness = defaultCustomerNearness;
  return stubApi({
    'GET /planning-settings': () => Response.json(saved),
    'PUT /planning-settings': async (request) => {
      if (put !== undefined) {
        return put();
      }
      saved = (await request.clone().json()) as PlanningSettings;
      return Response.json(saved);
    },
    'GET /customer-nearness': () => Response.json(nearness),
    'PUT /customer-nearness': async (request) => {
      if (put !== undefined) {
        return put();
      }
      nearness = (await request.clone().json()) as CustomerNearness;
      return Response.json(nearness);
    },
  });
}

/** What was saved, by "PUT /path". */
async function saves(fetchMock: ReturnType<typeof stubApi>) {
  const puts = fetchMock.mock.calls.map(([request]) => request).filter(({ method }) => method === 'PUT');
  return Promise.all(
    puts.map(async (request) => [new URL(request.url).pathname, (await request.json()) as unknown] as const),
  );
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
    // Not the nearness, shared with the other administrators and left as it was.
    expect(await saves(fetchMock)).toEqual([['/api/planning-settings', { travel: 'time' }]]);
  });

  it('saves how near another appointment a slot is offered to the customers, apart from the road shown', async () => {
    const fetchMock = stubPlanning();
    const card = renderForm();

    const offered = await within(card).findByRole('region', { name: 'Créneaux proposés aux clients' });
    const slider = within(offered).getByRole('slider', { name: "Proche jusqu'à" });
    expect(slider).toHaveAttribute('aria-valuetext', '10 km');
    await userEvent.click(within(offered).getByRole('radio', { name: 'Temps de trajet (min)' }));
    fireEvent.change(slider, { target: { value: '20' } });
    expect(slider).toHaveAttribute('aria-valuetext', '20 min');
    const travel = within(card).getByRole('group', { name: 'Trajet affiché' });
    expect(within(travel).getByRole('radio', { name: 'Distance (km)' })).toBeChecked();
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(card).findByRole('status')).toHaveTextContent('Planification enregistrée.');
    expect(within(card).getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
    expect(await saves(fetchMock)).toEqual([['/api/customer-nearness', { travel: 'time', maximum: 20 }]]);
  });

  it('tells when the settings could not be saved, and keeps the choice', async () => {
    stubPlanning(() => new Response(null, { status: 500 }));
    const card = renderForm();

    const travel = await within(card).findByRole('group', { name: 'Trajet affiché' });
    await userEvent.click(within(travel).getByRole('radio', { name: 'Temps de trajet (min)' }));
    await userEvent.click(within(card).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(card).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    expect(within(travel).getByRole('radio', { name: 'Temps de trajet (min)' })).toBeChecked();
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
