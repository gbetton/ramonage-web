import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import fr from '../../i18n/locales/fr.json';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { CustomerSignInPage } from './CustomerSignInPage';

const signedIn = () => new Response(null, { status: 204 });
const wrong = () => new Response(null, { status: 401 });

async function renderPage(signIn: ApiResponses[string] = signedIn, signedInAs = 'nobody', search = '') {
  const fetchMock = stubApi({
    'GET /session': () => Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true }),
    'GET /instance': () => Response.json({ id: 'test' }),
    'GET /company': () => Response.json({ email: 'contact@example.com' }),
    'POST /customer-sign-in': signIn,
  });
  const router = renderRoutes(
    [
      { path: '/espace-client/connexion', element: <CustomerSignInPage /> },
      { path: '/espace-client/mot-de-passe', element: <p>Demande de lien</p> },
      { path: '/espace-client/mot-de-passe-oublie', element: <p>Demande de nouveau mot de passe</p> },
      { path: '/espace-client', element: <p>Espace du client</p> },
      { path: '/espace-client/rendez-vous', element: <p>Créneaux libres</p> },
      { path: '/', element: <p>Accueil</p> },
    ],
    `/espace-client/connexion${search}`,
  );
  await vi.waitFor(() => {
    expect(fetchMock).toHaveBeenCalled();
  });
  return { fetchMock, router };
}

const email = () => screen.getByLabelText('Adresse e-mail');
const password = () => screen.getByLabelText('Mot de passe');

async function signInWith(address: string, secret: string) {
  await userEvent.type(email(), address);
  await userEvent.type(password(), `${secret}{Enter}`);
}

describe('CustomerSignInPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('signs in within a session, then opens the space', async () => {
    const { fetchMock } = await renderPage();
    expect(screen.getByText('Annonay et alentours')).toBeInTheDocument();
    expect(email()).toHaveAttribute('autocomplete', 'username');
    expect(password()).toHaveAttribute('autocomplete', 'current-password');

    await signInWith(' Camille@Example.com', 'Ramonage7');

    expect(await screen.findByText('Espace du client')).toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).pathname)).toEqual([
      '/api/session',
      '/api/instance',
      '/api/customer-sign-in',
    ]);
    expect(await fetchMock.mock.lastCall?.[0].json()).toEqual({ email: 'camille@example.com', password: 'Ramonage7' });
  });

  it('says that the address or the password is wrong, without telling which, until one is changed', async () => {
    await renderPage(wrong);

    await signInWith('camille@example.com', 'Ramonage');

    expect(await screen.findByRole('alert')).toHaveTextContent('Adresse e-mail ou mot de passe incorrect.');
    expect(email()).toHaveValue('camille@example.com');
    await userEvent.type(password(), '7');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('tells to wait after too many attempts', async () => {
    await renderPage(() => new Response(null, { status: 429 }));

    await signInWith('camille@example.com', 'Ramonage7');

    expect(await screen.findByRole('alert')).toHaveTextContent('Trop de tentatives. Réessayez dans une heure.');
  });

  it('tells any other failure apart from a wrong password', async () => {
    await renderPage(() => new Response(null, { status: 500 }));

    await signInWith('camille@example.com', 'Ramonage7');

    expect(await screen.findByRole('alert')).toHaveTextContent('Une erreur est survenue.');
    expect(screen.getByRole('button', { name: 'Se connecter' })).toBeEnabled();
  });

  it('sends nothing without an address and a password', async () => {
    const { fetchMock } = await renderPage();

    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }));

    expect(email()).toHaveFocus();
    expect(email()).toHaveAccessibleDescription('Saisissez une adresse comme nom@exemple.fr.');
    expect(password()).toHaveAccessibleDescription('Saisissez votre mot de passe.');
    expect(fetchMock).toHaveBeenCalledOnce();
  });

  it('goes to Google through the back end', async () => {
    await renderPage();

    expect(screen.getByRole('link', { name: 'Se connecter avec Google' })).toHaveAttribute(
      'href',
      '/oauth2/authorization/google-customer',
    );
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('says that the Google account is no customer’s, and whom to write to', async () => {
    await renderPage(signedIn, 'nobody', '?erreur=compte-inconnu');

    expect(await screen.findByRole('link', { name: 'Écrire à contact@example.com' })).toHaveAttribute(
      'href',
      'mailto:contact@example.com',
    );
    const alert = screen.getByRole('alert');
    expect(alert).toHaveTextContent("Nous ne trouvons pas d'espace client pour ce compte Google.");
    expect(alert).toHaveTextContent('Essayez avec un autre compte Google, ou écrivez-nous');
  });

  it.each([
    ['trop-de-tentatives', 'Trop de tentatives. Réessayez dans une heure.'],
    ['echec', 'Une erreur est survenue. Réessayez dans un instant.'],
  ])('tells why Google signed nobody in: %s', async (error, message) => {
    await renderPage(signedIn, 'nobody', `?erreur=${error}`);

    expect(screen.getByRole('alert')).toHaveTextContent(message);
  });

  it('leads a customer without a password to where they choose it', async () => {
    await renderPage();

    await userEvent.click(screen.getByRole('link', { name: 'Activer mon compte' }));

    expect(screen.getByText('Demande de lien')).toBeInTheDocument();
  });

  it('leads a customer who forgot their password to where they replace it', async () => {
    await renderPage();

    await userEvent.click(screen.getByRole('link', { name: 'Mot de passe oublié ?' }));

    expect(screen.getByText('Demande de nouveau mot de passe')).toBeInTheDocument();
  });

  it('leads back to the home page from the name of the company', async () => {
    await renderPage();

    await userEvent.click(screen.getByRole('link', { name: fr.company.name }));

    expect(screen.getByText('Accueil')).toBeInTheDocument();
  });

  it('leads back to the home page with "Retour"', async () => {
    const { router } = await renderPage();

    await userEvent.click(screen.getByRole('link', { name: 'Retour' }));

    expect(router.state.location).toMatchObject({ pathname: '/', search: '' });
  });

  it('opens the free slots for a customer who signs in to get an appointment', async () => {
    await renderPage(signedIn, 'nobody', '?pour=rendez-vous');

    await signInWith('camille@example.com', 'Ramonage7');

    expect(await screen.findByText('Créneaux libres')).toBeInTheDocument();
  });

  it.each([
    ['Retour', '/?pour=rendez-vous'],
    ['Se connecter avec Google', '/oauth2/authorization/google-customer?pour=rendez-vous'],
    ['Mot de passe oublié ?', '/espace-client/mot-de-passe-oublie?pour=rendez-vous'],
    ['Activer mon compte', '/espace-client/mot-de-passe?pour=rendez-vous'],
  ])('keeps in mind, through "%s", that the customer wants an appointment', async (name, address) => {
    await renderPage(signedIn, 'nobody', '?pour=rendez-vous');

    expect(screen.getByRole('link', { name })).toHaveAttribute('href', address);
  });

  it('opens the space at once for a customer already signed in', async () => {
    await renderPage(signedIn, 'customer');

    expect(await screen.findByText('Espace du client')).toBeInTheDocument();
  });
});
