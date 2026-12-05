import { act, screen, within } from '@testing-library/react';
import { focusManager } from '@tanstack/react-query';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { WorkingHoursForm } from './WorkingHoursForm';
import type { WorkingHours } from './useWorkingHours';
import { defaultWorkingHours } from './workingHoursFixtures';

function renderForm() {
  renderRoutes([{ path: '/', element: <WorkingHoursForm /> }], '/');
}

/** A back end that keeps the working hours saved. */
function stubWorkingHours(put?: (hours: WorkingHours) => Response) {
  let saved = defaultWorkingHours;
  return stubApi({
    'GET /working-hours': () => Response.json(saved),
    'PUT /working-hours': async (request) => {
      const hours = (await request.clone().json()) as WorkingHours;
      if (put !== undefined) {
        return put(hours);
      }
      saved = hours;
      return Response.json(saved);
    },
  });
}

describe('WorkingHoursForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the working hours, every half hour from 6 h to 22 h', async () => {
    stubWorkingHours();
    renderForm();

    const card = screen.getByRole('region', { name: 'Horaires de travail' });
    const morning = await within(card).findByRole('group', { name: 'Matin' });
    expect(within(morning).getByRole('combobox', { name: 'Début du matin' })).toHaveValue('08:00');
    expect(within(morning).getByRole('combobox', { name: 'Fin du matin' })).toHaveValue('12:00');
    const afternoon = within(card).getByRole('group', { name: 'Après-midi' });
    expect(within(afternoon).getByRole('combobox', { name: "Début de l'après-midi" })).toHaveValue('13:00');
    expect(within(afternoon).getByRole('combobox', { name: "Fin de l'après-midi" })).toHaveValue('18:00');
    const options = within(morning).getAllByRole('option', { name: /h/ });
    expect(options.at(0)).toHaveTextContent('6 h 00');
    expect(options.at(-1)).toHaveTextContent('22 h 00');
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
  });

  it('saves the changed hours', async () => {
    const fetchMock = stubWorkingHours();
    renderForm();

    await userEvent.selectOptions(await screen.findByRole('combobox', { name: "Début de l'après-midi" }), '13:30');
    await userEvent.selectOptions(screen.getByRole('combobox', { name: "Fin de l'après-midi" }), '18:30');
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Horaires enregistrés.');
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
    const put = fetchMock.mock.calls.map(([request]) => request).find((request) => request.method === 'PUT');
    expect(await put?.json()).toEqual({
      morning: { start: '08:00', end: '12:00' },
      afternoon: { start: '13:30', end: '18:30' },
    });

    // Changing them again hides the confirmation.
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Début du matin' }), '07:30');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('tells why invalid hours cannot be saved', async () => {
    stubWorkingHours();
    renderForm();

    await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Fin du matin' }), '13:30');
    expect(screen.getByRole('alert')).toHaveTextContent("Le matin doit finir avant le début de l'après-midi.");
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();

    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Fin du matin' }), '08:00');
    expect(screen.getByRole('alert')).toHaveTextContent('Chaque période doit finir après son début.');
    expect(screen.getByRole('combobox', { name: 'Fin du matin' })).toHaveAttribute('aria-invalid', 'true');

    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Fin du matin' }), '12:30');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeEnabled();
  });

  it('follows the hours changed by another administrator, unless they were changed here', async () => {
    let saved = defaultWorkingHours;
    const fetchMock = stubApi({ 'GET /working-hours': () => Response.json(saved) });
    renderForm();
    const morningStart = await screen.findByRole('combobox', { name: 'Début du matin' });

    /** The hours are loaded again when the window comes back to the front. */
    async function reload(hours: WorkingHours) {
      saved = hours;
      const requests = fetchMock.mock.calls.length;
      act(() => {
        focusManager.setFocused(false);
        focusManager.setFocused(true);
      });
      await vi.waitFor(() => {
        expect(fetchMock.mock.calls.length).toBeGreaterThan(requests);
      });
      // Lets the answer reach the form.
      await act(() => Promise.resolve());
    }

    try {
      await reload({ ...defaultWorkingHours, morning: { start: '07:00', end: '11:30' } });
      await vi.waitFor(() => {
        expect(morningStart).toHaveValue('07:00');
      });
      expect(screen.getByRole('combobox', { name: 'Fin du matin' })).toHaveValue('11:30');
      expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();

      await userEvent.selectOptions(morningStart, '09:00');
      await reload({ ...defaultWorkingHours, morning: { start: '07:30', end: '11:00' } });
      expect(morningStart).toHaveValue('09:00');
      expect(screen.getByRole('combobox', { name: 'Fin du matin' })).toHaveValue('11:30');
      expect(screen.getByRole('button', { name: 'Enregistrer' })).toBeEnabled();
    } finally {
      focusManager.setFocused(undefined);
    }
  });

  it('tells when the hours are refused or could not be saved', async () => {
    let status = 400;
    stubWorkingHours(() => new Response(null, { status }));
    renderForm();

    await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Début du matin' }), '07:00');
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(await screen.findByRole('alert')).toHaveTextContent("Ces horaires n'ont pas été acceptés. Vérifiez-les.");

    status = 500;
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Début du matin' }), '07:30');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(await screen.findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
  });

  it('tells when the hours could not be loaded', async () => {
    stubApi({ 'GET /working-hours': () => new Response(null, { status: 500 }) });
    renderForm();

    expect(await screen.findByRole('alert')).toHaveTextContent("Les horaires n'ont pas pu être chargés.");
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
  });
});
