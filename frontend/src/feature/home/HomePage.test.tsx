import { screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { HomePage } from './HomePage';

function renderPage(company: ApiResponses[string]) {
  const fetchMock = stubApi({
    'GET /session': () => Response.json({ signedInAs: 'nobody', publicSiteOpen: true }),
    'GET /company': company,
  });
  renderRoutes([{ path: '/', element: <HomePage appPath="/clients" /> }], '/');
  return fetchMock;
}

describe('HomePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it.each([
    ['06 39 98 12 34', 'tel:0639981234'],
    ['+33 6 39 98 12 34', 'tel:+33639981234'],
  ])('offers to call the company at %s', async (phone, address) => {
    renderPage(() => Response.json({ phone }));

    const link = await screen.findByRole('link', { name: `Appeler le ${phone}` });
    expect(link).toHaveAttribute('href', address);
  });

  it.each<[string, ApiResponses[string]]>([
    ['no number is set', () => Response.json({})],
    ['the server fails', () => new Response(null, { status: 500 })],
    ['the server does not answer yet', noAnswer],
  ])('shows the page without a call button when %s', async (_, company) => {
    const fetchMock = renderPage(company);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
    expect(screen.getByRole('heading', { name: 'Ramonage et nettoyage de toit' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Appeler/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
