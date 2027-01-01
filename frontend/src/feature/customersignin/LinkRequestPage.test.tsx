import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { LinkRequestPage } from './LinkRequestPage';

const accepted = () => new Response(null, { status: 204 });

function renderPage(responses: ApiResponses, page = <LinkRequestPage />) {
  const fetchMock = stubApi({
    'GET /company': () => Response.json({ phone: '06 39 98 12 34', email: 'contact@example.com' }),
    'GET /instance': () => Response.json({ id: 'test' }),
    ...responses,
  });
  renderRoutes([{ path: '/', element: page }], '/');
  return fetchMock;
}

const calls = (fetchMock: ReturnType<typeof stubApi>) =>
  fetchMock.mock.calls.map(([request]) => `${request.method} ${new URL(request.url).pathname}`);

const askFor = (email: string) => userEvent.type(screen.getByLabelText('Adresse e-mail'), `${email}{Enter}`);

describe('LinkRequestPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('opens no session for a mere visit, and tells whom to write to', async () => {
    const fetchMock = renderPage({});

    expect(await screen.findByRole('link', { name: 'Écrire à contact@example.com' })).toHaveAttribute(
      'href',
      'mailto:contact@example.com',
    );
    expect(screen.getByText(/pas d'adresse sur votre fiche \? Écrivez-nous\./)).toBeInTheDocument();
    expect(calls(fetchMock)).toEqual(['GET /api/company']);
  });

  it('asks for the link in a session, then answers under the form without telling whether the address is known', async () => {
    const fetchMock = renderPage({ 'POST /customer-sign-in/link': accepted });
    await screen.findByRole('link', { name: /Écrire/ });

    await askFor(' Camille@Example.com');

    expect(await screen.findByRole('status')).toHaveTextContent(
      "Si cette adresse est sur votre fiche client, un lien vient d'y être envoyé. Il est valable 1 heure.",
    );
    expect(screen.getByRole('status')).toHaveTextContent('puis écrivez-nous.');
    expect(screen.getByRole('link', { name: 'Écrire à contact@example.com' })).toBeInTheDocument();
    expect(calls(fetchMock).slice(1)).toEqual(['GET /api/instance', 'POST /api/customer-sign-in/link']);
    expect(await fetchMock.mock.lastCall?.[0].json()).toEqual({ email: 'camille@example.com', forgotten: false });

    await userEvent.click(screen.getByRole('button', { name: 'Renvoyer le lien' }));
    expect(calls(fetchMock).filter((call) => call.startsWith('POST'))).toHaveLength(2);

    await userEvent.type(screen.getByLabelText('Adresse e-mail'), 'x');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Recevoir le lien' })).toBeInTheDocument();
  });

  it('asks for the link to replace a forgotten password, with the same answer', async () => {
    const fetchMock = renderPage({ 'POST /customer-sign-in/link': accepted }, <LinkRequestPage forgotten />);

    expect(screen.getByRole('heading', { name: 'Mot de passe oublié' })).toBeInTheDocument();
    expect(screen.getByText(/un lien pour choisir un nouveau mot de passe\./)).toBeInTheDocument();
    await askFor('camille@example.com');

    expect(await screen.findByRole('status')).toHaveTextContent(
      "Si cette adresse est sur votre fiche client, un lien vient d'y être envoyé. Il est valable 1 heure.",
    );
    expect(await fetchMock.mock.lastCall?.[0].json()).toEqual({ email: 'camille@example.com', forgotten: true });
  });

  it('does not send what is not an address', async () => {
    const fetchMock = renderPage({});

    await askFor('camille');

    const field = screen.getByLabelText('Adresse e-mail');
    expect(field).toHaveAccessibleDescription('Saisissez une adresse comme nom@exemple.fr.');
    expect(field).toHaveFocus();
    expect(calls(fetchMock)).toEqual(['GET /api/company']);
  });

  it('tells whoever types a Gmail address that Google needs no password, until the link is sent', async () => {
    renderPage({ 'POST /customer-sign-in/link': accepted });
    const field = screen.getByLabelText('Adresse e-mail');

    await userEvent.type(field, 'camille@gmail.co');
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
    await userEvent.type(field, 'm');

    expect(screen.getByRole('status')).toHaveTextContent('Vous avez une adresse Gmail');
    expect(screen.getByRole('link', { name: 'Se connecter avec Google' })).toHaveAttribute(
      'href',
      '/oauth2/authorization/google-customer',
    );

    await userEvent.type(field, '{Enter}');
    expect(await screen.findByText(/un lien vient d'y être envoyé/)).toBeInTheDocument();
    expect(screen.queryByText(/adresse Gmail/)).not.toBeInTheDocument();
  });

  it('says nothing of Google to a customer who forgot their password', async () => {
    renderPage({}, <LinkRequestPage forgotten />);

    await userEvent.type(screen.getByLabelText('Adresse e-mail'), 'camille@gmail.com');

    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('leads back to the sign-in', () => {
    renderPage({});

    expect(screen.getByRole('link', { name: 'Retour' })).toHaveAttribute('href', '/espace-client/connexion');
  });

  it('tells to wait after too many links', async () => {
    renderPage({ 'POST /customer-sign-in/link': () => new Response(null, { status: 429 }) });
    await screen.findByRole('link', { name: /Écrire/ });

    await askFor('camille@example.com');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Trop de liens demandés. Réessayez dans une heure, ou écrivez-nous.',
    );
    expect(screen.getByRole('link', { name: 'Écrire à contact@example.com' })).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it.each<[string, ApiResponses]>([
    ['the request', { 'POST /customer-sign-in/link': () => new Response(null, { status: 500 }) }],
    ['opening the session', { 'GET /instance': () => new Response(null, { status: 503 }) }],
  ])('keeps the address when %s fails', async (_, responses) => {
    renderPage(responses);

    await askFor('camille@example.com');

    expect(await screen.findByRole('alert')).toHaveTextContent('Une erreur est survenue.');
    expect(screen.getByLabelText('Adresse e-mail')).toHaveValue('camille@example.com');
    expect(screen.getByRole('button', { name: 'Recevoir le lien' })).toBeEnabled();
  });

  it('names no address to write to when none is set', async () => {
    renderPage({ 'GET /company': () => Response.json({}), 'POST /customer-sign-in/link': accepted });

    expect(screen.getByText(/pas d'adresse sur votre fiche \? Contactez-nous\./)).toBeInTheDocument();
    await askFor('camille@example.com');

    expect(await screen.findByRole('status')).toHaveTextContent('puis contactez-nous.');
    expect(screen.queryByRole('link', { name: /^Écrire à/ })).not.toBeInTheDocument();
  });
});
