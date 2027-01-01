import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi, type ApiResponses } from '../../test/api';
import { customerReads, renderCustomersPage as renderPage } from './testing';
import type { Customer } from './useCustomers';

const camille: Customer = {
  id: '11111111-1111-4111-8111-111111111111',
  firstName: 'Camille',
  lastName: 'Durand',
  phone: '06 12 34 56 78',
  address: '12 Rue des Lilas 74000 Annecy',
  inserts: ['wood'],
  fluePipe: true,
  heatingSystems: ['wood-stove', 'insert'],
  createdAt: '2026-12-01T09:00:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
};
const created: Customer = {
  id: '33333333-3333-4333-8333-333333333333',
  lastName: 'Roux',
  phone: '+33 6 23 45 67 89',
  email: 'ines.roux@example.com',
  address: '5 Impasse des Pins 74230 Thônes',
  inserts: ['gas'],
  fluePipe: false,
  heatingSystems: ['range-cooker'],
  createdAt: '2026-12-04T09:00:00Z',
  updatedAt: '2026-12-04T09:00:00Z',
};

const camilleEmail = 'camille.durand@example.com';

/** A back end that keeps the customers added or changed: camille, as given. */
function stubCustomers(initial: Customer = camille) {
  let customers = [initial];
  return stubApi({
    ...customerReads(() => customers, [camille, created]),
    'POST /customers': () => {
      customers = [...customers, created];
      return Response.json(created, { status: 201 });
    },
    [`PUT /customers/${camille.id}`]: async (request) => {
      const changed = { ...initial, ...((await request.clone().json()) as Partial<Customer>) };
      customers = [changed];
      return Response.json(changed);
    },
    'GET /addresses': () => Response.json([]),
  });
}

/** Types a valid name, phone and address: the required fields. */
async function fillRequiredFields(dialog: HTMLElement) {
  await userEvent.type(within(dialog).getByLabelText('Nom *'), 'Roux');
  await userEvent.type(within(dialog).getByLabelText('Téléphone *'), '06 23 45 67 89');
  await userEvent.type(within(dialog).getByRole('combobox', { name: 'Adresse *' }), 'Thônes');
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
    // No by default.
    expect(within(dialog).getByRole('button', { name: 'Non' })).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Gaz' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Fourneau' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('region', { name: 'Roux' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/clients/${created.id}`);
    expect(await sentBody(fetchMock, 'POST')).toEqual({
      lastName: 'Roux',
      phone: '+33 6 23 45 67 89',
      email: 'ines.roux@example.com',
      address: '5 Impasse des Pins 74230 Thônes',
      inserts: ['gas'],
      fluePipe: false,
      heatingSystems: ['range-cooker'],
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
    // The flue pipe always has an answer.
    expect(within(dialog).getByRole('group', { name: 'Tuyau de raccordement' })).not.toHaveAccessibleDescription();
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
    const notes = within(dialog).getByLabelText('Notes');
    expect(notes).toHaveAccessibleDescription(
      "Le client peut lire ces notes : n'écrivez que ce qui est exact et utile.",
    );
    await userEvent.type(notes, 'Chien dans le jardin.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByText('Chien dans le jardin.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await sentBody(fetchMock, 'PUT')).toEqual({
      firstName: 'Camille',
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: '12 Rue des Lilas 74000 Annecy',
      notes: 'Chien dans le jardin.',
      inserts: ['wood'],
      fluePipe: true,
      heatingSystems: ['wood-stove', 'insert'],
    });
  });

  it('chooses the appliances with toggle buttons', async () => {
    const fetchMock = stubCustomers();
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Modifier' }));
    const dialog = screen.getByRole('dialog', { name: 'Modifier le client' });
    const button = (name: string) => within(dialog).getByRole('button', { name });
    expect(button('Bois')).toHaveAttribute('aria-pressed', 'true');
    expect(button('Gaz')).toHaveAttribute('aria-pressed', 'false');
    expect(button('Oui')).toHaveAttribute('aria-pressed', 'true');
    expect(button('Insert')).toHaveAttribute('aria-pressed', 'true');

    await userEvent.click(button('Bois'));
    expect(button('Bois')).toHaveAttribute('aria-pressed', 'false');
    await userEvent.click(button('Mazout'));
    await userEvent.click(button('Gaz'));
    // One answer at a time: touching the answer chosen again keeps it.
    await userEvent.click(button('Oui'));
    expect(button('Oui')).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(button('Non'));
    expect(button('Oui')).toHaveAttribute('aria-pressed', 'false');
    expect(button('Non')).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(button('CESA system'));
    await userEvent.click(button('Poêle à bois'));
    await userEvent.click(button('Enregistrer'));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    const sent: unknown = await sentBody(fetchMock, 'PUT');
    // In the order of the choices, whatever the order they were touched in.
    expect(sent).toMatchObject({ inserts: ['gas', 'oil'], fluePipe: false, heatingSystems: ['insert', 'cesa'] });
  });

  it('adds a customer without any insert or heating system', async () => {
    const fetchMock = stubCustomers();
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await fillRequiredFields(dialog);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('region', { name: 'Roux' })).toBeInTheDocument();
    expect(await sentBody(fetchMock, 'POST')).toMatchObject({ inserts: [], fluePipe: false, heatingSystems: [] });
  });

  it('removes the inserts and the heating systems of a customer', async () => {
    const fetchMock = stubCustomers();
    renderPage(`/clients/${camille.id}`);

    const details = await screen.findByRole('region', { name: 'Camille Durand' });
    await userEvent.click(within(details).getByRole('button', { name: 'Modifier' }));
    const dialog = screen.getByRole('dialog', { name: 'Modifier le client' });
    for (const name of ['Bois', 'Poêle à bois', 'Insert']) {
      await userEvent.click(within(dialog).getByRole('button', { name }));
    }
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(await sentBody(fetchMock, 'PUT')).toMatchObject({ inserts: [], heatingSystems: [] });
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
      ...customerReads(() => [], []),
      'POST /customers': () => new Response(null, { status: 500 }),
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await fillRequiredFields(dialog);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Bois' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Insert' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    expect(within(dialog).getByLabelText('Nom *')).toHaveValue('Roux');
  });

  it('tells under the field whose number it already is, with a link, and keeps what was typed', async () => {
    const holder = { id: '55555555-5555-4555-8555-555555555555', firstName: 'Hugo', lastName: 'Arnaud' };
    stubApi({
      ...customerReads(() => [], []),
      'GET /addresses': () => Response.json([]),
      'POST /customers': () => Response.json({ code: 'phone_used', customer: holder }, { status: 409 }),
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await fillRequiredFields(dialog);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    const phone = within(dialog).getByLabelText('Téléphone *');
    await waitFor(() => {
      expect(phone).toHaveAccessibleDescription('Ce numéro est déjà celui de Hugo Arnaud.');
    });
    expect(phone).toHaveAttribute('aria-invalid', 'true');
    expect(phone).toHaveFocus();
    expect(within(dialog).queryByRole('alert')).not.toBeInTheDocument();
    // In a new tab: the form stays as it is.
    const link = within(dialog).getByRole('link', { name: 'Hugo Arnaud' });
    expect(link).toHaveAttribute('href', `/clients/${holder.id}`);
    expect(link).toHaveAttribute('target', '_blank');
    expect(within(dialog).getByLabelText('Nom *')).toHaveValue('Roux');

    await userEvent.type(phone, '{Backspace}9');
    expect(link).not.toBeInTheDocument();
  });

  describe('with an appointment planned', () => {
    const planned = { id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', startsAt: '2027-01-14T08:00:00Z' };
    const datesPath = `GET /customers/${camille.id}/appointment-dates`;
    const reason = "L'adresse ne peut pas être modifiée tant qu'un rendez-vous est prévu : jeu. 14 janv. 2027, 9 h.";

    async function edit(responses: ApiResponses) {
      const fetchMock = stubApi({
        ...customerReads(() => [camille], [camille]),
        'GET /addresses': () => Response.json([]),
        ...responses,
      });
      renderPage(`/clients/${camille.id}`);
      await userEvent.click(await screen.findByRole('button', { name: 'Modifier' }));
      return { dialog: within(screen.getByRole('dialog', { name: 'Modifier le client' })), fetchMock };
    }

    it('shows the address as a text, with a link to the appointment, and saves the rest', async () => {
      const { dialog, fetchMock } = await edit({
        [datesPath]: () => Response.json({ next: planned, planned }),
        [`PUT /customers/${camille.id}`]: () => Response.json(camille),
      });

      const address = await dialog.findByRole('group', { name: 'Adresse' });
      expect(address).toHaveTextContent(camille.address);
      expect(address).toHaveAccessibleDescription(reason);
      expect(dialog.queryByRole('combobox', { name: 'Adresse *' })).not.toBeInTheDocument();
      // In a new tab: the form stays as it is.
      const link = within(address).getByRole('link', { name: 'jeu. 14 janv. 2027, 9 h' });
      expect(link).toHaveAttribute('href', expect.stringContaining(planned.id));
      expect(link).toHaveAttribute('target', '_blank');

      await userEvent.type(dialog.getByLabelText('Notes'), 'Portail.');
      await userEvent.click(dialog.getByRole('button', { name: 'Enregistrer' }));

      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });
      expect(await sentBody(fetchMock, 'PUT')).toMatchObject({ address: camille.address, notes: 'Portail.' });
    });

    it('gives up the address typed in when an appointment was planned meanwhile, and says why', async () => {
      let refused = false;
      const { dialog, fetchMock } = await edit({
        [datesPath]: () => Response.json(refused ? { next: planned, planned } : {}),
        [`PUT /customers/${camille.id}`]: () => {
          refused = true;
          return Response.json({ code: 'appointment_planned' }, { status: 409 });
        },
      });

      await userEvent.type(dialog.getByRole('combobox', { name: 'Adresse *' }), ' Cedex');
      await userEvent.type(dialog.getByLabelText('Notes'), 'Portail.');
      await userEvent.click(dialog.getByRole('button', { name: 'Enregistrer' }));

      const address = await dialog.findByRole('group', { name: 'Adresse' });
      expect(address).toHaveAccessibleDescription(reason);
      expect(within(address).getByText(camille.address)).toBeInTheDocument();
      expect(dialog.queryByRole('alert')).not.toBeInTheDocument();
      expect(dialog.getByLabelText('Notes')).toHaveValue('Portail.');
      expect(await sentBody(fetchMock, 'PUT')).toMatchObject({ address: `${camille.address} Cedex` });
    });

    it('says that saving failed when the appointment is not known', async () => {
      const { dialog } = await edit({
        [datesPath]: () => new Response(null, { status: 500 }),
        [`PUT /customers/${camille.id}`]: () => Response.json({ code: 'appointment_planned' }, { status: 409 }),
      });

      await userEvent.type(dialog.getByRole('combobox', { name: 'Adresse *' }), ' Cedex');
      await userEvent.click(dialog.getByRole('button', { name: 'Enregistrer' }));

      expect(await dialog.findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
    });
  });

  it('tells under the field that the e-mail is already used, keeps what was typed, and saves another one', async () => {
    let customers: Customer[] = [];
    const fetchMock = stubApi({
      ...customerReads(() => customers, [created]),
      'GET /addresses': () => Response.json([]),
      'POST /customers': async (request) => {
        const { email } = (await request.clone().json()) as Partial<Customer>;
        if (email === camilleEmail) {
          return Response.json({ code: 'email_used' }, { status: 409 });
        }
        customers = [created];
        return Response.json(created, { status: 201 });
      },
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: '+ Nouveau client' }));
    const dialog = screen.getByRole('dialog');
    await fillRequiredFields(dialog);
    const email = within(dialog).getByLabelText('E-mail');
    await userEvent.type(email, camilleEmail);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    await waitFor(() => {
      expect(email).toHaveAccessibleDescription("Cette adresse est déjà celle d'un autre client.");
    });
    expect(email).toHaveAttribute('aria-invalid', 'true');
    expect(email).toHaveFocus();
    // Said once, not also as a failure to try again.
    expect(within(dialog).queryByRole('alert')).not.toBeInTheDocument();
    expect(email).toHaveValue(camilleEmail);
    expect(within(dialog).getByLabelText('Nom *')).toHaveValue('Roux');

    // Once the other record is corrected, the same address can be sent again.
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));
    await waitFor(() => {
      expect(fetchMock.mock.calls.filter(([request]) => request.method === 'POST')).toHaveLength(2);
    });

    await userEvent.clear(email);
    expect(email).toHaveAttribute('aria-invalid', 'false');
    await userEvent.type(email, 'ines.roux@example.com');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));
    expect(await screen.findByRole('region', { name: 'Roux' })).toBeInTheDocument();
  });
});
