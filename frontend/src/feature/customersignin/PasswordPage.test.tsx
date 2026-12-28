import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { PasswordPage } from './PasswordPage';

const saved = () => new Response(null, { status: 204 });
const notValid = () => new Response(null, { status: 410 });

function renderPage(hash: string, choosePassword: ApiResponses[string] = saved) {
  const fetchMock = stubApi({
    'GET /instance': () => Response.json({ id: 'test' }),
    'POST /customer-sign-in/password': choosePassword,
  });
  const router = renderRoutes(
    [
      { path: '/', element: <p>Accueil</p> },
      { path: '/espace-client/connexion', element: <p>Demande de lien</p> },
      { path: '/espace-client/mot-de-passe', element: <PasswordPage homePath="/" /> },
    ],
    `/espace-client/mot-de-passe${hash}`,
  );
  return { fetchMock, router };
}

const password = () => screen.getByLabelText('Mot de passe');
const repeated = () => screen.getByLabelText('Le même, une seconde fois');

async function choose(first: string, second = first) {
  await userEvent.type(password(), first);
  await userEvent.type(repeated(), `${second}{Enter}`);
}

describe('PasswordPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('saves the password with the token of the link, then leads to the home page', async () => {
    const { fetchMock } = renderPage('#the-token');

    expect(password()).toHaveAccessibleDescription(/^Au moins 8 caractères, avec 3 types parmi/);
    expect(password()).toHaveAttribute('autocomplete', 'new-password');
    await choose('Ramonage7');

    expect(await screen.findByRole('heading', { name: 'Mot de passe enregistré' })).toHaveFocus();
    expect(await fetchMock.mock.lastCall?.[0].json()).toEqual({ token: 'the-token', password: 'Ramonage7' });
    await userEvent.click(screen.getByRole('link', { name: "Retour à l'accueil" }));
    expect(screen.getByText('Accueil')).toBeInTheDocument();
  });

  it('sends nothing until the password follows the rule and is typed twice', async () => {
    const { fetchMock } = renderPage('#the-token');

    await choose('ramonage', 'ramonages');

    expect(password()).toHaveAccessibleDescription(/^Mélangez au moins 3 types de caractères\./);
    expect(password()).toHaveFocus();
    expect(repeated()).toHaveAccessibleDescription('Les deux mots de passe sont différents.');

    await userEvent.clear(password());
    await userEvent.type(password(), 'Ramonage7{Enter}');
    expect(password()).toBeValid();
    expect(repeated()).toHaveFocus();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('says that the link is not valid any more, and leads to a new one', async () => {
    renderPage('#the-token', notValid);

    await choose('Ramonage7');

    expect(await screen.findByRole('heading', { name: "Ce lien n'est plus valable" })).toHaveFocus();
    expect(screen.queryByLabelText('Mot de passe')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('link', { name: 'Demander un nouveau lien' }));
    expect(screen.getByText('Demande de lien')).toBeInTheDocument();
  });

  it('starts again with another link opened in the same tab', async () => {
    const { router } = renderPage('#the-token', notValid);
    await choose('Ramonage7');
    await screen.findByRole('heading', { name: "Ce lien n'est plus valable" });

    await act(() => router.navigate('/espace-client/mot-de-passe#another-token'));

    expect(password()).toHaveValue('');
  });

  it('asks for a new link when the address was cut', () => {
    renderPage('');

    expect(screen.getByRole('heading', { name: "Ce lien n'est plus valable" })).toBeInTheDocument();
  });

  it('keeps the password when saving it fails', async () => {
    renderPage('#the-token', () => new Response(null, { status: 500 }));

    await choose('Ramonage7');

    expect(await screen.findByRole('alert')).toHaveTextContent('Une erreur est survenue.');
    expect(password()).toHaveValue('Ramonage7');
    expect(screen.getByRole('button', { name: 'Enregistrer le mot de passe' })).toBeEnabled();
  });
});
