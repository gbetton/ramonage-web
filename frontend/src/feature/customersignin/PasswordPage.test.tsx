import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { PasswordPage } from './PasswordPage';

const saved = () => new Response(null, { status: 204 });
const notValid = () => new Response(null, { status: 410 });

function renderPage(hash: string, choosePassword: ApiResponses[string] = saved, path = '/espace-client/mot-de-passe') {
  const fetchMock = stubApi({
    'GET /instance': () => Response.json({ id: 'test' }),
    'POST /customer-sign-in/password': choosePassword,
  });
  const router = renderRoutes(
    [
      { path: '/espace-client/connexion', element: <p>Connexion</p> },
      { path: '/espace-client/mot-de-passe', element: <PasswordPage /> },
      { path: '/espace-client/mot-de-passe-oublie', element: <PasswordPage forgotten /> },
    ],
    `${path}${hash}`,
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

  it('saves the password with the token of the link, then leads to the sign-in', async () => {
    const { fetchMock } = renderPage('#the-token');

    expect(password()).toHaveAccessibleDescription(/^Au moins 8 caractères, avec 3 types parmi/);
    expect(password()).toHaveAttribute('autocomplete', 'new-password');
    await choose('Ramonage7');

    expect(await screen.findByRole('heading', { name: 'Mot de passe enregistré' })).toHaveFocus();
    expect(await fetchMock.mock.lastCall?.[0].json()).toEqual({ token: 'the-token', password: 'Ramonage7' });
    await userEvent.click(screen.getByRole('link', { name: 'Se connecter' }));
    expect(screen.getByText('Connexion')).toBeInTheDocument();
  });

  it('tells what the data is for before a first password, with the privacy policy in a new tab to keep what was typed', () => {
    renderPage('#the-token');

    const sentence = screen.getByText(
      /^Nous utilisons vos données pour préparer nos visites et vous laisser suivre vos rendez-vous\./,
    );
    expect(sentence).toBeVisible();
    const policy = within(sentence).getByRole('link', { name: 'Politique de confidentialité' });
    expect(policy).toHaveAttribute('href', '/confidentialite');
    expect(policy).toHaveAttribute('target', '_blank');
  });

  it('links to the privacy policy once: at the bottom again when the sentence has gone', async () => {
    renderPage('#the-token');
    expect(screen.getByRole('link', { name: 'Mentions légales' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Confidentialité' })).not.toBeInTheDocument();

    await choose('Ramonage7');

    await screen.findByRole('heading', { name: 'Mot de passe enregistré' });
    expect(screen.queryByText(/^Nous utilisons vos données/)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Confidentialité' })).toHaveAttribute('href', '/confidentialite');
  });

  it('does not tell it again in place of a forgotten password', () => {
    renderPage('#the-token', saved, '/espace-client/mot-de-passe-oublie');

    expect(password()).toBeInTheDocument();
    expect(screen.queryByText(/^Nous utilisons vos données/)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Confidentialité' })).toBeInTheDocument();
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
    expect(screen.getByRole('button', { name: 'Recevoir le lien' })).toBeInTheDocument();
  });

  it('leads from the link of a forgotten password to a new one of the same kind', async () => {
    renderPage('#the-token', notValid, '/espace-client/mot-de-passe-oublie');

    await choose('Ramonage7');
    await userEvent.click(await screen.findByRole('link', { name: 'Demander un nouveau lien' }));

    expect(screen.getByRole('heading', { name: 'Mot de passe oublié' })).toBeInTheDocument();
  });

  it('starts again with another link opened in the same tab', async () => {
    const { router } = renderPage('#the-token', notValid);
    await choose('Ramonage7');
    await screen.findByRole('heading', { name: "Ce lien n'est plus valable" });

    await act(() => router.navigate('/espace-client/mot-de-passe#another-token'));

    expect(password()).toHaveValue('');
  });

  it('asks for the link without the token of one', () => {
    renderPage('');

    expect(screen.getByRole('button', { name: 'Recevoir le lien' })).toBeInTheDocument();
  });

  it('keeps the password when saving it fails', async () => {
    renderPage('#the-token', () => new Response(null, { status: 500 }));

    await choose('Ramonage7');

    expect(await screen.findByRole('alert')).toHaveTextContent('Une erreur est survenue.');
    expect(password()).toHaveValue('Ramonage7');
    expect(screen.getByRole('button', { name: 'Enregistrer le mot de passe' })).toBeEnabled();
  });
});
