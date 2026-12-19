import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { notSignedIn, renderRoutes, signedInAdmin, stubApi } from '../../test/api';
import { SignInPage } from './SignInPage';

function renderSignIn(url: string, me = notSignedIn) {
  stubApi({
    'GET /me': me,
  });
  return renderRoutes(
    [
      { path: '/connexion', element: <SignInPage /> },
      { path: '/', element: <p>Accueil</p> },
    ],
    url,
  );
}

describe('SignInPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('offers to sign in with Gmail only', async () => {
    renderSignIn('/connexion');

    expect(await screen.findByRole('heading', { name: 'Bienvenue' })).toBeInTheDocument();
    expect(screen.queryByText(/instance/i)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Gmail' })).toHaveAttribute('href', '/oauth2/authorization/google');
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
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
      "Le compte ramonage@example.com n'a pas accordé toutes les autorisations demandées. Reconnectez-vous et cochez toutes les cases, dont l'accès aux contacts.",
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

  it('goes to the app when already signed in', async () => {
    const router = renderSignIn('/connexion', () => Response.json(signedInAdmin));

    expect(await screen.findByText('Accueil')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });
});
