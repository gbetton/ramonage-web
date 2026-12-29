import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  noAnswer,
  notSignedIn,
  renderRoutes,
  signedInAdmin,
  signedInAsCustomer,
  stubApi,
  type ApiResponses,
} from '../../test/api';
import { SignInPage } from './SignInPage';

const publicSite = (open: boolean) => () => Response.json({ signedInAs: 'nobody', publicSiteOpen: open });

function renderSignIn(
  url: string,
  me: ApiResponses[string] = notSignedIn,
  session: ApiResponses[string] = publicSite(true),
) {
  stubApi({
    'GET /me': me,
    'GET /session': session,
  });
  return renderRoutes(
    [
      { path: '/connexion', element: <SignInPage appPath="/clients" homePath="/" /> },
      { path: '/', element: <p>Accueil</p> },
      { path: '/clients', element: <p>Clients</p> },
    ],
    url,
  );
}

describe('SignInPage', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('offers to sign in with Google only', async () => {
    renderSignIn('/connexion');

    expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
    expect(screen.queryByText(/instance/i)).not.toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Se connecter avec Google' })).toHaveAttribute(
      'href',
      '/oauth2/authorization/google',
    );
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('offers to sign in to a customer too, whose session it replaces', async () => {
    renderSignIn('/connexion', signedInAsCustomer);

    expect(await screen.findByRole('link', { name: 'Se connecter avec Google' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('tells that the account is not an administrator', async () => {
    renderSignIn('/connexion?erreur=acces-refuse&compte=guest%40example.com');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Accès refusé');
    expect(alert).toHaveTextContent("Le compte guest@example.com n'est pas administrateur de cette instance.");
  });

  it.each([
    ['any text', 'Votre%20compte%20est%20bloqu%C3%A9.%20Appelez%20le%2001%2023%2045%2067%2089'],
    ['several lines', 'guest%40example.com%0AAppelez%20le%2001%2023%2045%2067%2089'],
    ['a too long address', `${'a'.repeat(250)}%40example.com`],
  ])('does not show %s given as the refused account', async (_, account) => {
    renderSignIn(`/connexion?erreur=acces-refuse&compte=${account}`);

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent("Ce compte n'est pas administrateur de cette instance.");
    expect(alert).not.toHaveTextContent('Appelez');
    expect(alert).not.toHaveTextContent('example.com');
  });

  it('tells that the account did not grant every permission', async () => {
    renderSignIn('/connexion?erreur=autorisations&compte=ramonage%40example.com');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Autorisations manquantes');
    expect(alert).toHaveTextContent(
      "Le compte ramonage@example.com n'a pas accordé toutes les autorisations demandées. Reconnectez-vous et cochez toutes les cases, dont l'accès aux contacts et à l'agenda.",
    );
  });

  it('tells to wait after too many attempts', async () => {
    renderSignIn('/connexion?erreur=trop-de-tentatives');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Trop de tentatives');
    expect(alert).toHaveTextContent('Patientez dix minutes, puis réessayez.');
  });

  it('tells that the sign-in failed', async () => {
    renderSignIn('/connexion?erreur=echec');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Connexion impossible');
    expect(alert).toHaveTextContent("La connexion avec Google n'a pas abouti. Réessayez.");
  });

  it('offers to sign in only once the server answers, and tells when it is waking up', async () => {
    vi.useFakeTimers();
    renderSignIn('/connexion', noAnswer);

    expect(screen.getByRole('button', { name: 'Se connecter avec Google' })).toBeDisabled();
    expect(screen.queryByRole('link', { name: 'Se connecter avec Google' })).not.toBeInTheDocument();
    expect(screen.getByRole('status')).toBeEmptyDOMElement();

    await act(() => vi.advanceTimersByTimeAsync(3100));
    expect(screen.getByRole('status')).toHaveTextContent('Le serveur se réveille, encore quelques secondes.');
  });

  it('tells that the server cannot be reached, and offers to sign in once it answers', async () => {
    let me = () => new Response(null, { status: 503 });
    renderSignIn('/connexion?erreur=echec', () => me());

    expect(await screen.findByText('Serveur injoignable')).toBeInTheDocument();
    expect(screen.getAllByRole('alert')).toHaveLength(1);
    expect(screen.queryByRole('link', { name: 'Se connecter avec Google' })).not.toBeInTheDocument();

    me = notSignedIn;
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByRole('link', { name: 'Se connecter avec Google' })).toBeInTheDocument();
    expect(screen.queryByText('Serveur injoignable')).not.toBeInTheDocument();
  });

  it('goes back to the home page while the public site is open', async () => {
    const router = renderSignIn('/connexion?erreur=echec');

    await userEvent.click(await screen.findByRole('link', { name: "Retour à l'accueil" }));

    expect(await screen.findByText('Accueil')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });

  it.each([
    ['the public site is closed', publicSite(false)],
    ['the server fails to tell whether the public site is open', () => new Response(null, { status: 503 })],
  ])('does not offer the home page when %s', async (_, session) => {
    renderSignIn('/connexion', notSignedIn, session);

    expect(await screen.findByRole('link', { name: 'Se connecter avec Google' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: "Retour à l'accueil" })).not.toBeInTheDocument();
  });

  it('goes to the app when already signed in', async () => {
    const router = renderSignIn('/connexion', () => Response.json(signedInAdmin));

    expect(await screen.findByText('Clients')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/clients');
  });
});
