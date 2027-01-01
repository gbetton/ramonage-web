import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import fr from '../../i18n/locales/fr.json';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { RequireCustomerAccount } from '../auth/RequireCustomerAccount';
import { personalData, spaceCustomer, waitingRequest } from './customerSpaceFixtures';
import { AccountDeletedPage } from './AccountDeletedPage';
import { CustomerSpacePage } from './CustomerSpacePage';

const camille = () => Response.json(spaceCustomer);

/** Without an appointment planned: the address can be changed. */
const { nextAppointment, ...withoutAppointment } = spaceCustomer;
const free = { 'GET /customer-space/me': () => Response.json(withoutAppointment) };

/** The value shown under a label, in a card. */
function valueIn(card: string, label: string) {
  const term = within(screen.getByRole('region', { name: card })).getByText(label);
  return term.nextElementSibling;
}

/** Opens the space with a session that says who is signed in, one answer after the other. */
function renderPage(sessions: string[], responses: ApiResponses = {}) {
  const session = vi.fn(() => {
    const signedInAs = sessions[Math.min(session.mock.calls.length, sessions.length) - 1];
    return Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true });
  });
  stubApi({ 'GET /session': session, 'GET /customer-space/me': camille, ...responses });
  // As inside RequireCustomerAccount, which waits for the session.
  return renderRoutes(
    [
      {
        path: '/espace-client',
        element: (
          <RequireCustomerAccount homePath="/">
            <CustomerSpacePage />
          </RequireCustomerAccount>
        ),
      },
      {
        path: '/espace-client/compte-supprime',
        element: (
          <RequireCustomerAccount homePath="/">
            <AccountDeletedPage />
          </RequireCustomerAccount>
        ),
      },
      { path: '/espace-client/connexion', element: <p>Connexion</p> },
      { path: '/', element: <p>Accueil</p> },
    ],
    '/espace-client',
  );
}

describe('CustomerSpacePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('greets the customer by their name', async () => {
    renderPage(['customer']);

    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
  });

  it('greets a customer recorded without a first name', async () => {
    renderPage(['customer'], {
      'GET /customer-space/me': () => Response.json({ ...spaceCustomer, firstName: undefined }),
    });

    expect(await screen.findByRole('heading', { name: 'Bonjour Durand' })).toBeInTheDocument();
  });

  it('shows when and where the next appointment takes place, and what for', async () => {
    renderPage(['customer']);

    const next = await screen.findByRole('region', { name: 'Prochain rendez-vous' });
    expect(within(next).getByText('Jeudi 14 janvier 2027 à 9 h')).toBeInTheDocument();
    expect(within(next).getByText('12 Rue des Lilas 74000 Annecy')).toBeInTheDocument();
    expect(
      within(next)
        .getAllByRole('listitem')
        .map((tag) => tag.textContent),
    ).toEqual(['Ramonage', 'Nettoyage de toit']);
  });

  it('says that no appointment is planned', async () => {
    const withoutNext = { ...spaceCustomer, nextAppointment: undefined };
    renderPage(['customer'], { 'GET /customer-space/me': () => Response.json(withoutNext) });

    const next = await screen.findByRole('region', { name: 'Prochain rendez-vous' });
    expect(next).toHaveTextContent('Prochain rendez-vousAucun rendez-vous prévu.');
  });

  it('leads to the page to ask for an appointment', async () => {
    renderPage(['customer']);

    const ask = await screen.findByRole('link', { name: 'Demander un rendez-vous' });
    expect(ask).toHaveAttribute('href', '/espace-client/rendez-vous');
    expect(screen.queryByRole('region', { name: 'Demande de rendez-vous' })).not.toBeInTheDocument();
  });

  it('shows the request that waits for an answer', async () => {
    renderPage(['customer'], {
      'GET /customer-space/me': () => Response.json({ ...spaceCustomer, appointmentRequest: waitingRequest }),
    });

    const request = await screen.findByRole('region', { name: 'Demande de rendez-vous' });
    expect(request).toHaveTextContent('En attente de réponse');
    expect(valueIn('Demande de rendez-vous', 'Prestations')).toHaveTextContent('Ramonage, Nettoyage de toit');
    expect(request).not.toHaveTextContent('Votre message');
    expect(valueIn('Demande de rendez-vous', 'Créneau')).toHaveTextContent(
      /^Mercredi 20 janvier 2027 de 14 h 30 à 17 h 30$/,
    );
    expect(screen.queryByRole('link', { name: /Demander|Choisir/ })).not.toBeInTheDocument();
  });

  it('shows the message of a request as plain text', async () => {
    const message = '<b>Le portail</b> est au fond.\nMerci';
    renderPage(['customer'], {
      'GET /customer-space/me': () =>
        Response.json({ ...spaceCustomer, appointmentRequest: { ...waitingRequest, message } }),
    });

    await screen.findByRole('region', { name: 'Demande de rendez-vous' });
    expect(valueIn('Demande de rendez-vous', 'Votre message')?.textContent).toBe(message);
  });

  it('numbers the slots of a request in order of preference', async () => {
    const earlier = { startsAt: '2027-01-14T08:00:00Z', endsAt: '2027-01-14T11:00:00Z' };
    const slots = [...waitingRequest.slots, earlier];
    renderPage(['customer'], {
      'GET /customer-space/me': () =>
        Response.json({ ...spaceCustomer, appointmentRequest: { ...waitingRequest, slots } }),
    });

    const request = await screen.findByRole('region', { name: 'Demande de rendez-vous' });
    expect(valueIn('Demande de rendez-vous', 'Créneaux, par ordre de préférence')).toHaveTextContent(
      '1Mercredi 20 janvier 2027 de 14 h 30 à 17 h 302Jeudi 14 janvier 2027 de 9 h à 12 h',
    );
    expect(request).toHaveTextContent('Le ramoneur retiendra un de ces créneaux.');
    expect(within(request).queryByRole('button', { name: /Retirer/ })).not.toBeInTheDocument();
  });

  describe('cancelling the waiting request', () => {
    const cancelIn = async (region: HTMLElement) =>
      userEvent.click(within(region).getByRole('button', { name: 'Annuler la demande' }));

    /** Opens the space with a waiting request, then asks to cancel it. */
    async function askToCancel(answer: () => Response, then: object = {}) {
      let answered = false;
      renderPage(['customer'], {
        'GET /customer-space/me': () =>
          Response.json({ ...spaceCustomer, appointmentRequest: waitingRequest, ...(answered ? then : {}) }),
        'DELETE /customer-space/appointment-request': () => {
          answered = true;
          return answer();
        },
      });
      await cancelIn(await screen.findByRole('region', { name: 'Demande de rendez-vous' }));
      return screen.getByRole('dialog', { name: 'Annuler votre demande ?' });
    }

    it('cancels it once confirmed, and offers to ask again', async () => {
      const dialog = await askToCancel(() => Response.json(spaceCustomer));
      await cancelIn(dialog);

      expect(await screen.findByText('Votre demande est annulée.')).toHaveAttribute('role', 'status');
      expect(screen.queryByRole('region', { name: 'Demande de rendez-vous' })).not.toBeInTheDocument();
      expect(screen.getByRole('link', { name: 'Demander un rendez-vous' })).toBeInTheDocument();
    });

    it('keeps it when the customer changes their mind', async () => {
      const cancelled = vi.fn(() => Response.json(spaceCustomer));
      const dialog = await askToCancel(cancelled);
      await userEvent.click(within(dialog).getByRole('button', { name: 'Garder la demande' }));

      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(screen.getByRole('region', { name: 'Demande de rendez-vous' })).toBeInTheDocument();
      expect(cancelled).not.toHaveBeenCalled();
    });

    it('shows the answer that came meanwhile, accepted or refused', async () => {
      const answered = () => Response.json({ code: 'request_answered' }, { status: 409 });
      const dialog = await askToCancel(answered, { appointmentRequest: { ...waitingRequest, state: 'refused' } });
      await cancelIn(dialog);

      expect(await screen.findByRole('alert')).toHaveTextContent('Votre demande a reçu une réponse entre-temps');
      expect(screen.getByRole('region', { name: 'Demande de rendez-vous' })).toHaveTextContent('Refusée');
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('says in the dialog that it failed, to try again', async () => {
      const dialog = await askToCancel(() => new Response(null, { status: 500 }));
      await cancelIn(dialog);

      expect(await within(dialog).findByRole('alert')).toHaveTextContent("La demande n'a pas pu être annulée.");
      expect(within(dialog).getByRole('button', { name: 'Annuler la demande' })).toBeEnabled();
    });
  });

  it('says that the request was refused, and offers to choose another slot', async () => {
    renderPage(['customer'], {
      'GET /customer-space/me': () =>
        Response.json({ ...spaceCustomer, appointmentRequest: { ...waitingRequest, state: 'refused' } }),
    });

    const request = await screen.findByRole('region', { name: 'Demande de rendez-vous' });
    expect(request).toHaveTextContent('Refusée');
    expect(request).not.toHaveTextContent('En attente');
    expect(within(request).getByRole('link', { name: 'Choisir un autre créneau' })).toHaveAttribute(
      'href',
      '/espace-client/rendez-vous',
    );
  });

  it('shows when the last appointment took place, and what for', async () => {
    renderPage(['customer']);

    const label = await screen.findByText('Dernier rendez-vous :');
    expect(label.parentElement).toHaveTextContent('Dernier rendez-vous : Mardi 13 janvier 2026 à 14 h Ramonage');
  });

  it('says that there was no appointment yet', async () => {
    const withoutLast = { ...spaceCustomer, lastAppointment: undefined };
    renderPage(['customer'], { 'GET /customer-space/me': () => Response.json(withoutLast) });

    const label = await screen.findByText('Dernier rendez-vous :');
    expect(label.parentElement).toHaveTextContent('Dernier rendez-vous : Aucun');
    expect(screen.queryByRole('link', { name: /rendez-vous passés/ })).not.toBeInTheDocument();
  });

  it('shows the phone number, the email address and the address of the customer', async () => {
    renderPage(['customer']);

    expect(await screen.findByRole('heading', { name: 'Votre compte' })).toBeInTheDocument();
    expect(valueIn('Votre compte', 'Téléphone')).toHaveTextContent('06 39 98 45 67');
    expect(valueIn('Votre compte', 'E-mail')).toHaveTextContent('camille.durand@exemple.fr');
    expect(valueIn('Votre compte', 'Adresse')).toHaveTextContent('12 Rue des Lilas 74000 Annecy');
  });

  it('shows no email address to a customer recorded without one', async () => {
    renderPage(['customer'], {
      'GET /customer-space/me': () => Response.json({ ...spaceCustomer, email: undefined }),
    });

    const card = await screen.findByRole('region', { name: 'Votre compte' });
    expect(within(card).queryByText('E-mail')).not.toBeInTheDocument();
  });

  describe('changing the contact details', () => {
    async function edit(responses: ApiResponses = {}, sessions = ['customer']) {
      renderPage(sessions, { ...free, ...responses });
      await userEvent.click(await screen.findByRole('button', { name: 'Modifier vos coordonnées' }));
      return {
        phone: screen.getByRole('textbox', { name: 'Téléphone' }),
        address: screen.getByRole('combobox', { name: 'Adresse' }),
      };
    }

    const save = () => userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    it('saves the phone number and the address, then shows them', async () => {
      const sent: unknown[] = [];
      const { phone, address } = await edit({
        'PUT /customer-space/contact-details': async (request) => {
          const body = (await request.json()) as object;
          sent.push(body);
          return Response.json({ ...withoutAppointment, ...body });
        },
        'GET /customer-space/addresses': () =>
          Response.json([{ label: '3 Avenue de Genève 74000 Annecy', street: '3 Avenue de Genève', city: 'Annecy' }]),
      });
      expect(phone).toHaveValue('06 39 98 45 67');
      expect(phone).toHaveFocus();
      expect(screen.queryByRole('button', { name: 'Supprimer mon compte' })).not.toBeInTheDocument();

      await userEvent.clear(phone);
      await userEvent.type(phone, '0450112233');
      await userEvent.clear(address);
      await userEvent.type(address, '3 avenue de gen');
      await userEvent.click(await screen.findByRole('option', { name: /3 Avenue de Genève/ }));
      await save();

      expect(await screen.findByRole('button', { name: 'Modifier vos coordonnées' })).toHaveFocus();
      expect(sent).toEqual([{ phone: '04 50 11 22 33', address: '3 Avenue de Genève 74000 Annecy' }]);
      expect(valueIn('Votre compte', 'Téléphone')).toHaveTextContent('04 50 11 22 33');
      expect(valueIn('Votre compte', 'Adresse')).toHaveTextContent('3 Avenue de Genève 74000 Annecy');
    });

    it('refuses a number that is not valid and an empty address, under their fields', async () => {
      const { phone, address } = await edit();

      await userEvent.type(phone, '{Backspace}');
      await userEvent.clear(address);
      await save();

      expect(phone).toHaveAccessibleDescription('Saisissez le numéro au format 06 12 34 56 78 ou +33 6 12 34 56 78.');
      expect(phone).toHaveFocus();
      expect(address).toHaveAccessibleDescription('Saisissez votre adresse.');

      await userEvent.clear(phone);
      expect(phone).toHaveAccessibleDescription('Saisissez votre numéro de téléphone.');
    });

    it('gives up the changes', async () => {
      const { phone } = await edit();

      await userEvent.clear(phone);
      await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));

      expect(valueIn('Votre compte', 'Téléphone')).toHaveTextContent('06 39 98 45 67');
      expect(screen.getByRole('button', { name: 'Modifier vos coordonnées' })).toHaveFocus();
    });

    it('keeps what is typed when saving fails', async () => {
      const { address } = await edit({
        'PUT /customer-space/contact-details': () => new Response(null, { status: 500 }),
      });

      await userEvent.type(address, ' Cedex');
      await save();

      expect(await screen.findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
      expect(address).toHaveValue('12 Rue des Lilas 74000 Annecy Cedex');
    });

    const reason =
      "Votre rendez-vous du jeudi 14 janvier 2027 à 9\u00a0h est prévu à cette adresse. Pour changer d'adresse, annulez ce " +
      'rendez-vous ou appelez-nous.';

    it('shows the address as a text while an appointment is planned, and saves the phone number', async () => {
      const sent: unknown[] = [];
      renderPage(['customer'], {
        'PUT /customer-space/contact-details': async (request) => {
          const body = (await request.json()) as object;
          sent.push(body);
          return Response.json({ ...spaceCustomer, ...body });
        },
      });
      await userEvent.click(await screen.findByRole('button', { name: 'Modifier vos coordonnées' }));

      const address = screen.getByRole('group', { name: 'Adresse' });
      expect(address).toHaveTextContent('12 Rue des Lilas 74000 Annecy');
      expect(address).toHaveAccessibleDescription(reason);
      expect(screen.queryByRole('combobox', { name: 'Adresse' })).not.toBeInTheDocument();

      const phone = screen.getByRole('textbox', { name: 'Téléphone' });
      await userEvent.clear(phone);
      await userEvent.type(phone, '0450112233');
      await save();

      expect(await screen.findByRole('button', { name: 'Modifier vos coordonnées' })).toHaveFocus();
      expect(sent).toEqual([{ phone: '04 50 11 22 33', address: '12 Rue des Lilas 74000 Annecy' }]);
    });

    it('gives up the address typed in when an appointment was planned meanwhile, and says why', async () => {
      let refused = false;
      const { address } = await edit({
        'GET /customer-space/me': () =>
          Response.json(refused ? { ...withoutAppointment, nextAppointment } : withoutAppointment),
        'PUT /customer-space/contact-details': () => {
          refused = true;
          return Response.json({ code: 'appointment_planned' }, { status: 409 });
        },
      });

      await userEvent.type(address, ' Cedex');
      await save();

      const fixed = await screen.findByRole('group', { name: 'Adresse' });
      expect(fixed).toHaveAccessibleDescription(reason);
      expect(within(fixed).getByText('12 Rue des Lilas 74000 Annecy')).toBeInTheDocument();
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('tells under the field that the number is already used, without telling whose it is', async () => {
      const { phone, address } = await edit({
        'PUT /customer-space/contact-details': () => Response.json({ code: 'phone_used' }, { status: 409 }),
      });

      await userEvent.clear(phone);
      await userEvent.type(phone, '0450112233');
      await userEvent.type(address, ' Cedex');
      await save();

      await vi.waitFor(() => {
        expect(phone).toHaveAccessibleDescription("Ce numéro est déjà celui d'un autre client.");
      });
      expect(phone).toHaveFocus();
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
      expect(address).toHaveValue('12 Rue des Lilas 74000 Annecy Cedex');

      await userEvent.type(phone, '{Backspace}4');
      expect(phone).toHaveAttribute('aria-invalid', 'false');
    });

    it('tells to wait after too many numbers, and keeps what was typed', async () => {
      const { phone, address } = await edit({
        'PUT /customer-space/contact-details': () => new Response(null, { status: 429 }),
      });

      await userEvent.clear(phone);
      await userEvent.type(phone, '0450112233');
      await userEvent.type(address, ' Cedex');
      await save();

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Trop de changements de numéro. Réessayez dans une heure.',
      );
      expect(phone).toHaveValue('04 50 11 22 33');
      expect(address).toHaveValue('12 Rue des Lilas 74000 Annecy Cedex');
    });

    it('leads to the sign-in when the session had ended', async () => {
      await edit({ 'PUT /customer-space/contact-details': () => new Response(null, { status: 403 }) }, [
        'customer',
        'nobody',
      ]);

      await save();

      expect(await screen.findByText('Connexion')).toBeInTheDocument();
    });
  });

  it('shows the installation of the customer', async () => {
    renderPage(['customer']);

    expect(await screen.findByRole('heading', { name: 'Vos appareils' })).toBeInTheDocument();
    expect(valueIn('Vos appareils', 'Inserts')).toHaveTextContent('Bois');
    expect(valueIn('Vos appareils', 'Systèmes de chauffage')).toHaveTextContent('Poêle à boisCheminée ouverte');
    expect(valueIn('Vos appareils', 'Tuyau de raccordement')).toHaveTextContent('Oui');
  });

  it('shows no empty line to a customer without an insert or a heating system', async () => {
    const roofOnly = { ...spaceCustomer, inserts: [], fluePipe: false, heatingSystems: [] };
    renderPage(['customer'], { 'GET /customer-space/me': () => Response.json(roofOnly) });

    expect(await screen.findByRole('heading', { name: 'Vos appareils' })).toBeInTheDocument();
    expect(valueIn('Vos appareils', 'Tuyau de raccordement')).toHaveTextContent('Non');
    expect(screen.queryByText('Inserts')).not.toBeInTheDocument();
    expect(screen.queryByText('Systèmes de chauffage')).not.toBeInTheDocument();
  });

  it('changes the installation, then shows it', async () => {
    const sent: unknown[] = [];
    renderPage(['customer'], {
      'PUT /customer-space/installation': async (request) => {
        const body = (await request.json()) as object;
        sent.push(body);
        return Response.json({ ...spaceCustomer, ...body });
      },
    });
    await userEvent.click(await screen.findByRole('button', { name: 'Modifier vos appareils' }));
    expect(screen.getByRole('button', { name: 'Bois', pressed: true })).toHaveFocus();

    for (const choice of ['Bois', 'Mazout', 'Gaz', 'Cheminée ouverte', 'Non']) {
      await userEvent.click(screen.getByRole('button', { name: choice }));
    }
    await userEvent.click(screen.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('button', { name: 'Modifier vos appareils' })).toHaveFocus();
    expect(sent).toEqual([{ inserts: ['gas', 'oil'], fluePipe: false, heatingSystems: ['wood-stove'] }]);
    expect(valueIn('Vos appareils', 'Inserts')).toHaveTextContent('GazMazout');
    expect(valueIn('Vos appareils', 'Systèmes de chauffage')).toHaveTextContent('Poêle à bois');
    expect(valueIn('Vos appareils', 'Tuyau de raccordement')).toHaveTextContent('Non');
  });

  it('changes a card while the other one is a form too', async () => {
    renderPage(['customer'], {
      ...free,
      'PUT /customer-space/installation': () => Response.json({ ...withoutAppointment, inserts: [] }),
    });
    await userEvent.click(await screen.findByRole('button', { name: 'Modifier vos coordonnées' }));
    await userEvent.type(screen.getByRole('combobox', { name: 'Adresse' }), ' Cedex');
    await userEvent.click(screen.getByRole('button', { name: 'Modifier vos appareils' }));

    const installation = within(screen.getByRole('region', { name: 'Vos appareils' }));
    await userEvent.click(installation.getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('button', { name: 'Modifier vos appareils' })).toBeInTheDocument();
    expect(screen.getByRole('combobox', { name: 'Adresse' })).toHaveValue('12 Rue des Lilas 74000 Annecy Cedex');
  });

  it.each(['nobody', 'administrator'])('leads to the sign-in when %s is signed in', async (kind) => {
    renderPage([kind]);

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('leads to the sign-in once the session has ended', async () => {
    renderPage(['customer', 'nobody'], { 'GET /customer-space/me': () => new Response(null, { status: 401 }) });

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('offers to try again when the server fails', async () => {
    const answers = [new Response(null, { status: 500 }), camille()];
    renderPage(['customer'], { 'GET /customer-space/me': () => answers.shift() ?? camille() });

    await userEvent.click(await screen.findByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
  });

  it('leads back to the home page from the name of the company', async () => {
    renderPage(['customer']);

    await userEvent.click(await screen.findByRole('link', { name: fr.company.name }));

    expect(screen.getByText('Accueil')).toBeInTheDocument();
  });

  it('signs out, then leads to the sign-in', async () => {
    renderPage(['customer'], { 'POST /logout': () => new Response(null, { status: 204 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('says that signing out failed while the session goes on', async () => {
    renderPage(['customer'], { 'POST /logout': () => new Response(null, { status: 500 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("La déconnexion n'a pas abouti. Réessayez.");
    expect(screen.getByRole('button', { name: 'Se déconnecter' })).toBeEnabled();
  });

  it('leads to the sign-in when the session had ended before signing out', async () => {
    renderPage(['customer', 'nobody'], { 'POST /logout': () => new Response(null, { status: 403 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('leads to the privacy policy, in a new tab to keep what is typed in the space', async () => {
    renderPage(['customer']);

    const footer = await screen.findByRole('contentinfo');
    const policy = within(footer).getByRole('link', { name: 'Politique de confidentialité' });
    expect(policy).toHaveAttribute('href', '/confidentialite');
    expect(policy).toHaveAttribute('target', '_blank');
  });

  describe('downloading the personal data', () => {
    const download = async () =>
      userEvent.click(await screen.findByRole('button', { name: 'Télécharger mes données' }));

    it('saves a page with the data kept about the customer', async () => {
      const files: Blob[] = [];
      const saved: string[] = [];
      vi.stubGlobal(
        'URL',
        Object.assign(class extends URL {}, {
          createObjectURL: (file: Blob) => `blob:${String(files.push(file))}`,
          revokeObjectURL: vi.fn(),
        }),
      );
      // jsdom follows no link: what the browser would save.
      const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
        this: HTMLAnchorElement,
      ) {
        saved.push(`${this.href} ${this.download}`);
      });
      renderPage(['customer'], { 'GET /customer-space/personal-data': () => Response.json(personalData) });

      await download();

      await vi.waitFor(() => {
        expect(saved).toEqual(['blob:1 mes-donnees-personnelles.html']);
      });
      expect(files[0]?.type).toBe('text/html');
      expect(await files[0]?.text()).toContain('Accès par le portail arrière.');
      click.mockRestore();
    });

    it('tells when the download failed, to try again', async () => {
      renderPage(['customer'], { 'GET /customer-space/personal-data': () => new Response(null, { status: 500 }) });

      await download();

      expect(await screen.findByRole('alert')).toHaveTextContent(
        "Vos données n'ont pas pu être téléchargées. Réessayez.",
      );
      expect(screen.getByRole('button', { name: 'Télécharger mes données' })).toBeEnabled();
    });

    it('leads to the sign-in when the session has ended meanwhile', async () => {
      renderPage(['customer', 'nobody'], {
        'GET /customer-space/personal-data': () => new Response(null, { status: 401 }),
      });

      await download();

      expect(await screen.findByText('Connexion')).toBeInTheDocument();
    });
  });

  describe('deleting the account', () => {
    /** Opens the confirmation of the card, and gives it. */
    async function askDeletion() {
      const card = await screen.findByRole('region', { name: 'Votre compte' });
      await userEvent.click(within(card).getByRole('button', { name: 'Supprimer mon compte' }));
      return screen.getByRole('dialog', { name: 'Supprimer votre compte ?' });
    }

    it('deletes the account once confirmed, then tells it, signed out', async () => {
      const deletion = vi.fn(() => new Response(null, { status: 204 }));
      const router = renderPage(['customer', 'nobody'], { ...free, 'DELETE /customer-space/account': deletion });

      const dialog = await askDeletion();
      expect(dialog).toHaveTextContent('vos rendez-vous passés et vos demandes sont supprimés');
      expect(deletion).not.toHaveBeenCalled();
      await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer mon compte' }));

      expect(await screen.findByRole('heading', { name: 'Votre compte est supprimé' })).toBeInTheDocument();
      expect(deletion).toHaveBeenCalledOnce();
      await userEvent.click(screen.getByRole('link', { name: "Retour à l'accueil" }));
      expect(router.state.location.pathname).toBe('/');
    });

    it('deletes nothing when the customer keeps their account', async () => {
      const deletion = vi.fn(() => new Response(null, { status: 204 }));
      renderPage(['customer'], { ...free, 'DELETE /customer-space/account': deletion });

      await userEvent.click(within(await askDeletion()).getByRole('button', { name: 'Garder mon compte' }));

      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(deletion).not.toHaveBeenCalled();
    });

    it('tells when the deletion failed', async () => {
      renderPage(['customer'], {
        ...free,
        'DELETE /customer-space/account': () => new Response(null, { status: 500 }),
      });

      const dialog = await askDeletion();
      await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer mon compte' }));

      expect(await within(dialog).findByRole('alert')).toHaveTextContent("La suppression n'a pas abouti. Réessayez.");
    });

    it('leads to the sign-in when the session has ended meanwhile', async () => {
      renderPage(['customer', 'nobody'], {
        ...free,
        'DELETE /customer-space/account': () => new Response(null, { status: 401 }),
      });

      const dialog = await askDeletion();
      await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer mon compte' }));

      expect(await screen.findByText('Connexion')).toBeInTheDocument();
    });

    /** Checks the dialog that says why the account stays, then closes it. */
    async function readReason() {
      const dialog = await screen.findByRole('dialog', { name: 'Un rendez-vous est prévu' });
      expect(dialog).toHaveTextContent(
        'Votre rendez-vous du jeudi 14 janvier 2027 à 9 h est prévu. ' +
          'Pour supprimer votre compte, appelez-nous pour annuler ce rendez-vous.',
      );
      expect(within(dialog).queryByRole('button', { name: 'Supprimer mon compte' })).not.toBeInTheDocument();
      await userEvent.click(within(dialog).getByRole('button', { name: 'Fermer' }));
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    }

    it('tells to call while an appointment is planned, and deletes nothing', async () => {
      const deletion = vi.fn(() => new Response(null, { status: 204 }));
      renderPage(['customer'], { 'DELETE /customer-space/account': deletion });

      const card = await screen.findByRole('region', { name: 'Votre compte' });
      await userEvent.click(within(card).getByRole('button', { name: 'Supprimer mon compte' }));

      await readReason();
      expect(deletion).not.toHaveBeenCalled();
    });

    it('tells which appointment was planned meanwhile', async () => {
      let planned = false;
      renderPage(['customer'], {
        'GET /customer-space/me': () => Response.json(planned ? spaceCustomer : withoutAppointment),
        'DELETE /customer-space/account': () => {
          planned = true;
          return new Response(null, { status: 409 });
        },
      });

      const dialog = await askDeletion();
      await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer mon compte' }));

      await readReason();
    });

    it('leads to the space when the last page is opened without any deletion', async () => {
      const router = renderPage(['customer']);
      await screen.findByRole('region', { name: 'Votre compte' });

      await act(() => router.navigate('/espace-client/compte-supprime'));

      expect(await screen.findByRole('region', { name: 'Votre compte' })).toBeInTheDocument();
      expect(router.state.location.pathname).toBe('/espace-client');
    });
  });
});
