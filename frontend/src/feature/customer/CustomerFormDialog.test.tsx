import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi } from '../../test/api';
import { renderCustomersPage as renderPage } from './testing';
import type { Customer } from './useCustomers';

const camille: Customer = {
  id: '11111111-1111-4111-8111-111111111111',
  firstName: 'Camille',
  lastName: 'Durand',
  phone: '06 12 34 56 78',
  address: '12 Rue des Lilas 74000 Annecy',
  createdAt: '2026-12-01T09:00:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
};
const created: Customer = {
  id: '33333333-3333-4333-8333-333333333333',
  lastName: 'Roux',
  phone: '+33 6 23 45 67 89',
  email: 'ines.roux@example.com',
  address: '5 Impasse des Pins 74230 Thônes',
  createdAt: '2026-12-04T09:00:00Z',
  updatedAt: '2026-12-04T09:00:00Z',
};

/** A back end that keeps the customers added or changed. */
function stubCustomers() {
  let customers = [camille];
  return stubApi({
    'GET /customers': () => Response.json(customers),
    'POST /customers': () => {
      customers = [...customers, created];
      return Response.json(created, { status: 201 });
    },
    [`PUT /customers/${camille.id}`]: async (request) => {
      const changed = { ...camille, ...((await request.clone().json()) as Partial<Customer>) };
      customers = [changed];
      return Response.json(changed);
    },
    'GET /addresses': () => Response.json([]),
  });
}

function sentBody(fetchMock: ReturnType<typeof stubApi>, method: string) {
  return fetchMock.mock.calls
    .map(([request]) => request)
    .find((request) => request.method === method)
    ?.json();
}

describe('CustomerFormDialog', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('adds a customer, then shows it', async () => {
    const fetchMock = stubCustomers();
    const router = renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog', { name: 'Nouveau client' });
    await userEvent.type(within(dialog).getByLabelText('Nom *'), 'Roux');
    await userEvent.type(within(dialog).getByLabelText('Téléphone *'), '+33 6 23 45 67 89');
    await userEvent.type(within(dialog).getByLabelText('E-mail'), 'ines.roux@example.com');
    await userEvent.type(
      within(dialog).getByRole('combobox', { name: 'Adresse *' }),
      '5 Impasse des Pins 74230 Thônes',
    );
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('region', { name: 'Roux' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/clients/${created.id}`);
    expect(await sentBody(fetchMock, 'POST')).toEqual({
      lastName: 'Roux',
      phone: '+33 6 23 45 67 89',
      email: 'ines.roux@example.com',
      address: '5 Impasse des Pins 74230 Thônes',
    });
  });

  it('shows what is missing or wrong under each field, and sends nothing', async () => {
    const fetchMock = stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Téléphone *'), '06 12 34 56');
    await userEvent.type(within(dialog).getByLabelText('E-mail'), 'camille');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(within(dialog).getByLabelText('Nom *')).toHaveAccessibleDescription('Saisissez le nom du client.');
    expect(within(dialog).getByLabelText('Nom *')).toHaveFocus();
    expect(within(dialog).getByLabelText('Téléphone *')).toHaveAccessibleDescription(
      'Saisissez le numéro au format 06 12 34 56 78 ou +33 6 12 34 56 78.',
    );
    expect(within(dialog).getByLabelText('Téléphone *')).toHaveAttribute('aria-invalid', 'true');
    expect(within(dialog).getByLabelText('E-mail')).toHaveAccessibleDescription(
      'Saisissez une adresse e-mail valide, en minuscules (ex. camille.durand@exemple.fr).',
    );
    expect(within(dialog).getByRole('combobox', { name: 'Adresse *' })).toHaveAccessibleDescription(
      "Saisissez l'adresse du client.",
    );
    expect(fetchMock.mock.calls.map(([request]) => request.method)).not.toContain('POST');

    // The errors follow the typing.
    await userEvent.type(within(dialog).getByLabelText('Téléphone *'), ' 78');
    expect(within(dialog).getByLabelText('Téléphone *')).toHaveAttribute('aria-invalid', 'false');
    await userEvent.clear(within(dialog).getByLabelText('E-mail'));
    await userEvent.type(within(dialog).getByLabelText('E-mail'), 'Camille.Durand@exemple.fr');
    expect(within(dialog).getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true');
  });

  it('keeps the caret in place when a digit is corrected in the middle of the phone', async () => {
    stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const phone = within(screen.getByRole('dialog')).getByLabelText<HTMLInputElement>('Téléphone *');
    await userEvent.type(phone, '0612345678');
    expect(phone).toHaveValue('06 12 34 56 78');

    // Removes the 3 of 34, then types a 9 in its place.
    await userEvent.type(phone, '{Backspace}', { initialSelectionStart: 7, initialSelectionEnd: 7 });
    expect(phone).toHaveValue('06 12 45 67 8');
    expect(phone.selectionStart).toBe(5);
    await userEvent.keyboard('9');

    expect(phone).toHaveValue('06 12 94 56 78');
    expect(phone.selectionStart).toBe(7);
  });

  it('checks each field while it is typed, before saving', async () => {
    const fetchMock = stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    const phone = within(dialog).getByLabelText('Téléphone *');
    const email = within(dialog).getByLabelText('E-mail');

    await userEvent.type(phone, '06 12');
    expect(phone).toHaveAccessibleDescription('Saisissez le numéro au format 06 12 34 56 78 ou +33 6 12 34 56 78.');
    // The fields not typed in yet show nothing.
    expect(within(dialog).getByLabelText('Nom *')).toHaveAttribute('aria-invalid', 'false');
    await userEvent.type(phone, ' 34 56 78');
    expect(phone).toHaveAttribute('aria-invalid', 'false');

    await userEvent.type(email, 'Camille');
    expect(email).toHaveAttribute('aria-invalid', 'true');
    await userEvent.clear(email);
    expect(email).toHaveAttribute('aria-invalid', 'false');

    await userEvent.type(within(dialog).getByLabelText('Nom *'), 'D');
    await userEvent.clear(within(dialog).getByLabelText('Nom *'));
    expect(within(dialog).getByLabelText('Nom *')).toHaveAccessibleDescription('Saisissez le nom du client.');
    expect(fetchMock.mock.calls.map(([request]) => request.method)).not.toContain('POST');
  });

  it('adds the spaces of the phone while it is typed', async () => {
    stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const phone = within(screen.getByRole('dialog')).getByLabelText('Téléphone *');

    await userEvent.type(phone, '012');
    expect(phone).toHaveValue('01 2');
    await userEvent.type(phone, '3456789');
    expect(phone).toHaveValue('01 23 45 67 89');
    expect(phone).toHaveAttribute('aria-invalid', 'false');

    await userEvent.clear(phone);
    await userEvent.type(phone, '+33612345678');
    expect(phone).toHaveValue('+33 6 12 34 56 78');
    expect(phone).toHaveAttribute('aria-invalid', 'false');
  });

  it('changes a customer, without asking for confirmation', async () => {
    const fetchMock = stubCustomers();
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Modifier' }));
    const dialog = screen.getByRole('dialog', { name: 'Modifier le client' });
    expect(within(dialog).getByLabelText('Prénom')).toHaveValue('Camille');
    expect(within(dialog).getByRole('combobox', { name: 'Adresse *' })).toHaveValue('12 Rue des Lilas 74000 Annecy');
    await userEvent.type(within(dialog).getByLabelText('Notes'), 'Chien dans le jardin.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByText('Chien dans le jardin.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await sentBody(fetchMock, 'PUT')).toEqual({
      firstName: 'Camille',
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: '12 Rue des Lilas 74000 Annecy',
      notes: 'Chien dans le jardin.',
    });
  });

  it('closes at once when nothing changed', async () => {
    stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    await userEvent.click(screen.getByRole('button', { name: 'Fermer' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('asks before losing the changes', async () => {
    stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const form = screen.getByRole('dialog', { name: 'Nouveau client' });
    await userEvent.type(within(form).getByLabelText('Nom *'), 'Roux');
    await userEvent.click(within(form).getByRole('button', { name: 'Annuler' }));

    const confirm = screen.getByRole('dialog', { name: 'Abandonner les modifications ?' });
    await userEvent.click(within(confirm).getByRole('button', { name: 'Continuer la saisie' }));
    expect(screen.queryByRole('dialog', { name: 'Abandonner les modifications ?' })).not.toBeInTheDocument();
    expect(within(form).getByLabelText('Nom *')).toHaveValue('Roux');

    // Escape asks the same.
    form.dispatchEvent(new Event('cancel', { cancelable: true }));
    await userEvent.click(await screen.findByRole('button', { name: 'Abandonner' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('keeps the form open when saving failed', async () => {
    stubApi({
      'GET /customers': () => Response.json([]),
      'POST /customers': () => new Response(null, { status: 500 }),
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Nom *'), 'Roux');
    await userEvent.type(within(dialog).getByLabelText('Téléphone *'), '06 23 45 67 89');
    await userEvent.type(within(dialog).getByRole('combobox', { name: 'Adresse *' }), 'Thônes');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    expect(within(dialog).getByLabelText('Nom *')).toHaveValue('Roux');
  });
});
