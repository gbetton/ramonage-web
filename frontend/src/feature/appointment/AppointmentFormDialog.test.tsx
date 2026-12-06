import { fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import type { Customer } from '../customer/useCustomers';
import { AppointmentFormDialog } from './AppointmentFormDialog';
import { camille } from '../customer/customerFixtures';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';

const elise: Customer = {
  ...camille,
  id: '33333333-3333-4333-8333-333333333333',
  firstName: 'Élise',
  lastName: 'Martin',
  address: "8 Place de l'Église 74150 Rumilly",
};

function renderDialog(onClose = vi.fn(), customer?: Customer) {
  renderRoutes(
    [
      {
        path: '/',
        element: (
          <AppointmentFormDialog
            appointment={undefined}
            day={new Date(2026, 11, 7)}
            customer={customer}
            onSaved={vi.fn()}
            onClose={onClose}
          />
        ),
      },
    ],
    '/',
  );
  return screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
}

describe('AppointmentFormDialog', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('tells which fields are missing, and goes to the first one', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
    });
    const dialog = renderDialog();

    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(dialog).toHaveTextContent('Choisissez un client dans la liste.');
    expect(dialog).toHaveTextContent("Choisissez l'heure de début.");
    expect(dialog).toHaveTextContent("Choisissez l'heure de fin.");
    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveFocus();
  });

  it('wants a customer from the list', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
    });
    const dialog = renderDialog();

    await userEvent.type(within(dialog).getByRole('combobox', { name: 'Client *' }), 'Inconnu');

    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
    expect(dialog).not.toHaveTextContent('Choisissez un client dans la liste.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));
    expect(dialog).toHaveTextContent('Choisissez un client dans la liste.');
  });

  it('offers slots of 30 minutes within the working hours, the end after the start, never across the break', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
    });
    const dialog = renderDialog();
    const start = within(dialog).getByRole('combobox', { name: 'Début *' });
    const end = within(dialog).getByRole('combobox', { name: 'Fin *' });

    expect(end).toBeDisabled();
    await within(start).findByRole('option', { name: '8 h 00' });
    const startTimes = within(start)
      .getAllByRole('option')
      .map((option) => option.textContent);
    expect(startTimes.slice(0, 4)).toEqual(['Choisir', '8 h 00', '8 h 30', '9 h 00']);
    expect(startTimes).toContain('11 h 30');
    expect(startTimes).not.toContain('12 h 00');
    expect(startTimes).not.toContain('12 h 30');
    expect(startTimes).toContain('13 h 00');
    expect(startTimes.at(-1)).toBe('17 h 30');
    expect(startTimes).toHaveLength(19);

    await userEvent.selectOptions(start, '10:30');
    expect(end).toHaveValue('11:30');
    expect(
      within(end)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Choisir', '11 h 00', '11 h 30', '12 h 00']);
    await userEvent.selectOptions(end, '11:00');
    expect(dialog).toHaveTextContent('Durée : 30 min');

    // An end chosen stays while it can end the appointment, and another is proposed otherwise.
    await userEvent.selectOptions(start, '09:00');
    expect(end).toHaveValue('11:00');
    await userEvent.selectOptions(start, '17:30');
    expect(end).toHaveValue('18:00');
  });

  it('picks a customer with the keyboard, among those that match', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille, elise]),
    });
    const dialog = renderDialog();
    const field = within(dialog).getByRole('combobox', { name: 'Client *' });

    await userEvent.type(field, '74');
    expect(within(await within(dialog).findByRole('listbox')).getAllByRole('option')).toHaveLength(2);
    await userEvent.keyboard('{ArrowDown}{ArrowDown}{ArrowUp}{ArrowUp}{Enter}');
    expect(field).toHaveValue('Martin Élise - Rumilly');

    await userEvent.clear(field);
    await userEvent.type(field, 'Rumilly');
    expect(within(await within(dialog).findByRole('listbox')).getByRole('option')).toHaveTextContent('Martin Élise');
    await userEvent.keyboard('{Escape}');
    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Nouveau rendez-vous' })).toBeInTheDocument();
  });

  it('colors the slots near another appointment, up to 10 km at each opening, or as far as chosen', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /appointments': () =>
        Response.json([
          { id: 'a1', customer: elise, startsAt: new Date(2026, 11, 7, 9).toISOString(), durationMinutes: 60 },
        ]),
      [`GET /customers/${camille.id}/distances`]: () =>
        Response.json([{ customerId: elise.id, meters: 25_000, seconds: 1300 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog(vi.fn(), camille);

    const slider = within(dialog).getByRole('slider', { name: "Proche jusqu'à" });
    expect(slider).toHaveAttribute('aria-valuetext', '10 km');
    await vi.waitFor(() => {
      expect(within(dialog).getByRole('button', { name: 'Commencer à 8 h' }).className).toMatch(/far/);
    });
    fireEvent.change(slider, { target: { value: '30' } });

    expect(within(dialog).getByText('30 km')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: "Commencer à 8 h, près d'un rendez-vous" })).toBeInTheDocument();
  });

  it('starts with the customer given', () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
    });
    const dialog = renderDialog(vi.fn(), camille);

    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveValue('Durand Camille - Annecy');
  });

  it('closes at once without change, and after a confirmation with one', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
    });
    const onClose = vi.fn();
    const dialog = renderDialog(onClose);

    await userEvent.click(within(dialog).getByRole('button', { name: 'Fermer' }));
    expect(onClose).toHaveBeenCalledTimes(1);

    await userEvent.type(within(dialog).getByLabelText('Notes'), 'Chien.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));
    const confirm = screen.getByRole('dialog', { name: 'Abandonner les modifications ?' });
    await userEvent.click(within(confirm).getByRole('button', { name: 'Continuer la saisie' }));
    expect(onClose).toHaveBeenCalledTimes(1);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));
    await userEvent.click(
      within(screen.getByRole('dialog', { name: 'Abandonner les modifications ?' })).getByRole('button', {
        name: 'Abandonner',
      }),
    );
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('tells when saving failed', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
      'POST /appointments': () => new Response(null, { status: 500 }),
    });
    const dialog = renderDialog(vi.fn(), camille);

    await within(dialog).findByRole('option', { name: '9 h 00' });
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:00');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
  });

  it('tells when the slot is already taken', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /customers': () => Response.json([camille]),
      'POST /appointments': () => new Response(null, { status: 409 }),
    });
    const dialog = renderDialog(vi.fn(), camille);

    await within(dialog).findByRole('option', { name: '9 h 00' });
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:00');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Ce créneau est déjà pris par un autre rendez-vous. Choisissez un autre horaire.',
    );
  });
});
