import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { HomePanel } from './HomePanel';

const stored = () => new Response(null, { status: 204 });

function renderPanel({
  callback = stored,
  phone,
}: { callback?: ApiResponses[string]; phone?: string | undefined } = {}) {
  const sent: unknown[] = [];
  stubApi({
    'POST /callback': async (request) => {
      sent.push(await request.json());
      return callback(request);
    },
  });
  renderRoutes([{ path: '/', element: <HomePanel companyPhone={phone} customerSignInPath={undefined} /> }], '/');
  return sent;
}

const click = (name: string | RegExp) => userEvent.click(screen.getByRole('button', { name }));

async function openForm() {
  await click('Prendre un rendez-vous');
  await click(/Je suis un nouveau client/);
}

async function fill({
  services = ['Ramonage'],
  lastName = 'Durand',
  firstName = 'Camille',
  phone = '0639984567',
  town = 'Annecy',
} = {}) {
  for (const name of services) {
    await userEvent.click(screen.getByRole('checkbox', { name }));
  }
  await userEvent.type(screen.getByLabelText('Nom'), lastName);
  await userEvent.type(screen.getByLabelText('Prénom'), firstName);
  await userEvent.type(screen.getByLabelText('Téléphone'), phone);
  await userEvent.type(screen.getByLabelText('Commune'), town);
}

describe('HomePanel', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('sends the request of a new customer, then confirms it with what was sent', async () => {
    const sent = renderPanel();
    await openForm();
    await fill({ lastName: ' Durand ', firstName: ' Camille ' });
    await click('Demander un appel');

    expect(await screen.findByRole('heading', { name: 'Demande envoyée' })).toHaveFocus();
    expect(sent).toEqual([
      {
        services: ['chimney-sweeping'],
        inserts: [],
        lastName: 'Durand',
        firstName: 'Camille',
        phone: '06 39 98 45 67',
        town: 'Annecy',
      },
    ]);
    expect(screen.getAllByRole('definition').map((answer) => answer.textContent)).toEqual([
      'Ramonage',
      'Durand',
      'Camille',
      '06 39 98 45 67',
      'Annecy',
    ]);

    await click('Fermer');
    expect(screen.getByRole('button', { name: 'Prendre un rendez-vous' })).toHaveFocus();
  });

  it('sends both services, in the same order whichever is chosen first', async () => {
    const sent = renderPanel();
    await openForm();
    await fill({ services: ['Nettoyage de toit', 'Ramonage'] });
    await click('Demander un appel');

    expect(await screen.findByText('Ramonage, nettoyage de toit')).toBeInTheDocument();
    expect(sent).toEqual([expect.objectContaining({ services: ['chimney-sweeping', 'roof-cleaning'] })]);
  });

  it('sends the insert types given for chimney sweeping, in the same order whichever is chosen first', async () => {
    const sent = renderPanel();
    await openForm();
    expect(screen.queryByRole('group', { name: "Quel type d'insert avez-vous ?" })).not.toBeInTheDocument();
    await fill({ services: ['Ramonage', 'Mazout', 'Bois'] });
    expect(screen.getByRole('group', { name: "Quel type d'insert avez-vous ?" })).toHaveAccessibleDescription(
      'Facultatif, un ou plusieurs. Si vous ne savez pas, nous en parlerons au téléphone.',
    );
    await click('Demander un appel');

    expect(await screen.findByText('Bois, mazout')).toBeInTheDocument();
    expect(sent).toEqual([expect.objectContaining({ services: ['chimney-sweeping'], inserts: ['wood', 'oil'] })]);
  });

  it('sends no insert type with roof cleaning alone, even if one had been chosen before', async () => {
    const sent = renderPanel();
    await openForm();
    await fill({ services: ['Ramonage', 'Bois', 'Ramonage', 'Nettoyage de toit'] });
    expect(screen.queryByRole('checkbox', { name: 'Bois' })).not.toBeInTheDocument();
    await click('Demander un appel');

    expect(await screen.findByRole('heading', { name: 'Demande envoyée' })).toBeInTheDocument();
    expect(screen.queryByText('Inserts')).not.toBeInTheDocument();
    expect(sent).toEqual([expect.objectContaining({ services: ['roof-cleaning'], inserts: [] })]);
  });

  it('asks for a service when none is left, and sends nothing', async () => {
    const sent = renderPanel();
    await openForm();
    await fill({ services: ['Ramonage', 'Ramonage'] });
    await click('Demander un appel');

    const sweeping = screen.getByRole('checkbox', { name: 'Ramonage' });
    expect(sweeping).toHaveFocus();
    expect(sweeping).toBeInvalid();
    expect(screen.getByRole('group', { name: 'De quoi avez-vous besoin ?' })).toHaveAccessibleDescription(
      'Un seul choix, ou les deux. Choisissez au moins un service.',
    );
    expect(sent).toEqual([]);

    await userEvent.click(screen.getByText('Mousses, lichens et feuilles'));
    expect(screen.getByRole('checkbox', { name: 'Nettoyage de toit' })).toBeChecked();
    expect(screen.queryByText('Choisissez au moins un service.')).not.toBeInTheDocument();
  });

  it('asks for each missing field under it, and sends nothing', async () => {
    const sent = renderPanel();
    await openForm();
    await click('Demander un appel');

    expect(screen.getByLabelText('Nom')).toHaveAccessibleDescription('Saisissez votre nom.');
    expect(screen.getByLabelText('Prénom')).toHaveAccessibleDescription('Saisissez votre prénom.');
    expect(screen.getByLabelText('Téléphone')).toHaveAccessibleDescription(/Saisissez votre numéro de téléphone\./);
    expect(screen.getByLabelText('Commune')).toHaveAccessibleDescription('Saisissez votre commune.');
    expect(screen.getByText('Choisissez au moins un service.')).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'Ramonage' })).toHaveFocus();

    await userEvent.type(screen.getByLabelText('Nom'), 'Durand');
    expect(screen.queryByText('Saisissez votre nom.')).not.toBeInTheDocument();
    expect(sent).toEqual([]);
  });

  it('refuses a phone that is not French, and sends nothing', async () => {
    const sent = renderPanel();
    await openForm();
    await fill({ phone: '063998' });
    await click('Demander un appel');

    expect(screen.getByLabelText('Téléphone')).toBeInvalid();
    expect(screen.getByLabelText('Téléphone')).toHaveFocus();
    expect(screen.getByText(/Saisissez le numéro au format 06 12 34 56 78/)).toBeInTheDocument();
    expect(sent).toEqual([]);
  });

  it.each<[string, ApiResponses[string], string | undefined, string]>([
    [
      'the server fails',
      () => new Response(null, { status: 500 }),
      '06 39 98 12 34',
      "Votre demande n'a pas pu être envoyée. Réessayez, ou appelez le 06 39 98 12 34.",
    ],
    [
      'the server cannot be reached',
      () => Promise.reject(new TypeError('Failed to fetch')),
      undefined,
      "Votre demande n'a pas pu être envoyée. Réessayez.",
    ],
    [
      'there were too many requests',
      () => new Response(null, { status: 429 }),
      undefined,
      "Trop de demandes pour l'instantVotre demande n'a pas été envoyée. Réessayez dans une heure.",
    ],
  ])('keeps what was typed when %s', async (_, callback, phone, message) => {
    const sent = renderPanel({ callback, phone });
    await openForm();
    await fill();
    await click('Demander un appel');

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByRole('checkbox', { name: 'Ramonage' })).toBeChecked();
    expect(screen.getByLabelText('Nom')).toHaveValue('Durand');
    expect(screen.getByLabelText('Prénom')).toHaveValue('Camille');
    expect(screen.getByLabelText('Téléphone')).toHaveValue('06 39 98 45 67');
    expect(screen.getByLabelText('Commune')).toHaveValue('Annecy');

    await click('Demander un appel');
    await vi.waitFor(() => {
      expect(sent).toHaveLength(2);
    });
  });

  it('tells that sending fails without a network, rather than wait', async () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    renderPanel({ callback: () => Promise.reject(new TypeError('Failed to fetch')) });
    await openForm();
    await fill();
    await click('Demander un appel');

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    vi.restoreAllMocks();
  });

  it('sends what a robot puts in the hidden field, for the server to refuse it', async () => {
    const sent = renderPanel({ callback: () => new Response(null, { status: 400 }) });
    await openForm();
    const trap = screen.getByLabelText('Laissez ce champ vide');
    expect(trap.closest('[inert]')).toBeInTheDocument();
    await fill();
    await userEvent.type(trap, 'Buy now');
    await click('Demander un appel');

    expect(await screen.findByRole('alert')).toHaveTextContent("Votre demande n'a pas pu être envoyée. Réessayez.");
    expect(sent).toEqual([expect.objectContaining({ lastName: 'Durand', subject: 'Buy now' })]);
  });

  it('offers to call the company after too many requests', async () => {
    renderPanel({ callback: () => new Response(null, { status: 429 }), phone: '06 39 98 12 34' });
    await openForm();
    await fill();
    await click('Demander un appel');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Réessayez dans une heure, ou appelez-nous.');
    expect(within(alert).getByRole('link', { name: 'Appeler le 06 39 98 12 34' })).toHaveAttribute(
      'href',
      'tel:0639981234',
    );
  });

  it('offers to call only when the number is known', async () => {
    renderPanel({ phone: '06 39 98 12 34' });
    await click('Prendre un rendez-vous');

    const call = screen.getByRole('link', { name: /Je préfère appeler/ });
    expect(call).toHaveAttribute('href', 'tel:0639981234');
    expect(within(call).getByText('06 39 98 12 34')).toBeInTheDocument();
  });

  it('goes back one step at a time, and keeps the focus in the panel', async () => {
    renderPanel();
    await click('Prendre un rendez-vous');
    expect(screen.getByRole('heading', { name: 'Prendre un rendez-vous' })).toHaveFocus();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();

    await click(/Je suis un nouveau client/);
    expect(screen.getByRole('heading', { name: 'Nouveau client ? On vous appelle' })).toHaveFocus();

    await click('Retour');
    await click('Retour');
    expect(screen.getByRole('button', { name: 'Prendre un rendez-vous' })).toHaveFocus();
  });

  it('does not take the focus when the page opens', () => {
    renderPanel();

    expect(document.body).toHaveFocus();
  });
});
