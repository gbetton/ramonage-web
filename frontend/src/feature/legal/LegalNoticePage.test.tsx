import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderRoutes } from '../../test/api';
import { LegalNoticePage } from './LegalNoticePage';

/** The part of the page under the given title. */
function part(title: string) {
  const section = screen.getByRole('heading', { name: title }).closest('section');
  if (section === null) {
    throw new Error(`No section around "${title}"`);
  }
  return within(section);
}

describe('LegalNoticePage', () => {
  it('tells who runs the site and who hosts it, with links to call and to write', () => {
    renderRoutes([{ path: '/mentions-legales', element: <LegalNoticePage /> }], '/mentions-legales');

    const publisher = part('Éditeur du site');
    expect(publisher.getByText('Jérôme Betton, entrepreneur individuel (EI)')).toBeInTheDocument();
    expect(publisher.getByText('61 43 rue Pré Conta, 07430 Vernosc-lès-Annonay')).toBeInTheDocument();
    expect(publisher.getByText(/^SIRET : 809 360 266 00013/)).toBeInTheDocument();
    expect(publisher.getByRole('link', { name: '06 07 41 35 37' })).toHaveAttribute('href', 'tel:0607413537');
    expect(publisher.getByRole('link', { name: 'ramonage.jerome.betton@gmail.com' })).toHaveAttribute(
      'href',
      'mailto:ramonage.jerome.betton@gmail.com',
    );
    expect(part('Directeur de la publication').getByText('Jérôme Betton')).toBeInTheDocument();
    expect(part('Hébergeur').getByText('Google Cloud France')).toBeInTheDocument();
    expect(part('Hébergeur').getByRole('link', { name: '01 42 68 53 00' })).toHaveAttribute('href', 'tel:0142685300');
    expect(part('Médiateur de la consommation').getByText('À compléter')).toBeInTheDocument();
  });

  it('leads back to the home page, by "Retour" and by the name of the company', () => {
    renderRoutes([{ path: '/mentions-legales', element: <LegalNoticePage /> }], '/mentions-legales');

    expect(screen.getByRole('link', { name: 'Retour' })).toHaveAttribute('href', '/');
    expect(screen.getByRole('link', { name: 'Jérôme Betton' })).toHaveAttribute('href', '/');
  });
});
