import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { PrivacyPolicyPage } from './PrivacyPolicyPage';

function renderPage(company: { email?: string }) {
  stubApi({ 'GET /company': () => Response.json(company) });
  renderRoutes([{ path: '/confidentialite', element: <PrivacyPolicyPage /> }], '/confidentialite');
}

/** The part that unfolds under the given title. */
function part(title: string) {
  const details = screen.getByRole('heading', { name: title }).closest('details');
  if (details === null) {
    throw new Error(`Nothing unfolds under "${title}"`);
  }
  return details;
}

describe('PrivacyPolicyPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('sums up the essentials, with the contact address of the company', async () => {
    renderPage({ email: 'contact@example.com' });

    expect(await screen.findAllByRole('link', { name: 'contact@example.com' })).not.toHaveLength(0);
    for (const link of screen.getAllByRole('link', { name: 'contact@example.com' })) {
      expect(link).toHaveAttribute('href', 'mailto:contact@example.com');
    }
    expect(screen.getByRole('heading', { name: "L'essentiel" })).toBeInTheDocument();
    expect(screen.getByText(/^6 mois pour une demande de rappel, 3 ans/)).toBeInTheDocument();
  });

  it.each([{ email: 'contact@example.com' }, {}])(
    'tells the customers where to download their data, with %o',
    async (company) => {
      renderPage(company);

      expect(
        await screen.findByText(/vous pouvez aussi télécharger vos données depuis votre espace client\.$/),
      ).toBeInTheDocument();
    },
  );

  it('unfolds each part, the first one being open', async () => {
    renderPage({ email: 'contact@example.com' });

    expect(part('Qui est responsable de vos données')).toHaveAttribute('open');
    const uses = part('Ce que nous utilisons, pourquoi et combien de temps');
    expect(uses).not.toHaveAttribute('open');

    await userEvent.click(screen.getByRole('heading', { name: 'Ce que nous utilisons, pourquoi et combien de temps' }));

    expect(uses).toHaveAttribute('open');
    for (const situation of [
      'Vous demandez à être rappelé',
      'Vous êtes client',
      'Vous avez un espace client',
      'Vous utilisez le site',
    ]) {
      expect(within(uses).getByRole('heading', { name: situation })).toBeInTheDocument();
    }
  });

  it('tells who receives the data, and where to complain', () => {
    renderPage({});

    expect(within(part('Qui y a accès')).getByText('Google')).toBeInTheDocument();
    expect(within(part('Qui y a accès')).getByText('Neon (Databricks)')).toBeInTheDocument();
    expect(within(part('Qui y a accès')).getByText('IGN')).toBeInTheDocument();
    expect(within(part('Réclamation à la CNIL')).getByText('en ligne')).toHaveAttribute(
      'href',
      'https://www.cnil.fr/fr/plaintes',
    );
  });

  it('tells what the record of processing activities says of the customers', () => {
    renderPage({});

    const uses = part('Ce que nous utilisons, pourquoi et combien de temps');
    expect(uses).toHaveTextContent("ou après la création de votre fiche s'il n'y a ni l'un ni l'autre");
    expect(uses).toHaveTextContent(
      'la prestation convenue avec vous, même sans contrat écrit, ou votre demande avant celle-ci',
    );
    expect(part("Hors de l'Union européenne")).toHaveTextContent('sur son accord de traitement des données');
    expect(screen.getByText(/sauf si un rendez-vous est prévu ou en cours/)).toBeInTheDocument();
  });

  it('asks to write by post while no contact address is set', () => {
    renderPage({});

    const controller = part('Qui est responsable de vos données');
    expect(controller).toHaveTextContent('61 43 rue Pré Conta, 07430 Vernosc-lès-Annonay');
    expect(controller).toHaveTextContent('écrivez par courrier à cette adresse');
    expect(screen.queryByText(/@/)).not.toBeInTheDocument();
  });
});
