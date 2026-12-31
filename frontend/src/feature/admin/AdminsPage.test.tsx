import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { components } from '../../api/schema';
import { renderRoutes, signedInAdmin, stubApi, type ApiResponses } from '../../test/api';
import { defaultCustomerNearness, defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { AdminsPage } from './AdminsPage';

type Admin = components['schemas']['Admin'];

const primary: Admin = { email: 'principal@example.com', primary: true };
const self: Admin = {
  email: 'admin@example.com',
  name: 'Alex Bernard',
  primary: false,
  addedAt: '2026-12-02T09:00:00Z',
};
const secretariat: Admin = {
  email: 'secretariat@example.com',
  name: 'Secrétariat',
  primary: false,
  addedAt: '2026-12-03T09:00:00Z',
};

/** A back end with the given administrators; the list follows the additions and removals. */
function stubAdmins(initial: Admin[], overrides: ApiResponses = {}) {
  let admins = initial;
  return stubApi({
    'GET /me': () => Response.json(signedInAdmin),
    'GET /admins': () => Response.json(admins),
    'GET /company-settings': () => Response.json({}),
    'GET /site-opening': () => Response.json({ publicSite: false, customerAccount: false }),
    'GET /working-hours': () => Response.json(defaultWorkingHours),
    'GET /service-durations': () => Response.json({ chimneySweeping: 60, roofCleaning: 120 }),
    'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    'GET /customer-nearness': () => Response.json(defaultCustomerNearness),
    'GET /route-settings': () => Response.json({}),
    'GET /absences': () => Response.json([]),
    'PATCH /admins/secretariat%40example.com': async (request) => {
      // Reads a copy: the tests read the request too.
      const { name } = (await request.clone().json()) as { name?: string };
      admins = admins.map((admin) => {
        if (admin.email !== 'secretariat@example.com') {
          return admin;
        }
        const renamed: Admin = { email: admin.email, primary: admin.primary };
        if (admin.addedAt !== undefined) {
          renamed.addedAt = admin.addedAt;
        }
        if (name !== undefined) {
          renamed.name = name;
        }
        return renamed;
      });
      return Response.json(admins.find((admin) => admin.email === 'secretariat@example.com'));
    },
    'DELETE /admins/secretariat%40example.com': () => {
      admins = admins.filter((admin) => admin.email !== 'secretariat@example.com');
      return new Response(null, { status: 204 });
    },
    ...overrides,
  });
}

function renderPage() {
  return renderRoutes([{ path: '/administrateurs', element: <AdminsPage /> }], '/administrateurs');
}

function sentRequests(fetchMock: ReturnType<typeof stubApi>) {
  return fetchMock.mock.calls.map(([request]) => `${request.method} ${new URL(request.url).pathname}`);
}

describe('AdminsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the administrators who can sign in', async () => {
    stubAdmins([primary, self, secretariat]);
    renderPage();

    expect(screen.getByRole('heading', { name: 'Administrateurs' })).toBeInTheDocument();
    expect(screen.getByText('Seuls ces comptes Google peuvent se connecter.')).toBeInTheDocument();
    await screen.findByText('principal@example.com');
    const rows = screen.getAllByRole('row');
    expect(rows).toHaveLength(4);
    const [, primaryRow, selfRow, secretariatRow] = rows as [HTMLElement, HTMLElement, HTMLElement, HTMLElement];
    expect(primaryRow).toHaveTextContent('principal@example.com');
    expect(primaryRow).toHaveTextContent('Principal');
    expect(primaryRow).toHaveTextContent('Administrateur principal');
    expect(primaryRow).toHaveTextContent("Création de l'instance");
    expect(primaryRow).toHaveTextContent('Non supprimable');
    expect(selfRow).toHaveTextContent('Vous');
    expect(selfRow).toHaveTextContent('2 déc. 2026');
    expect(selfRow).toHaveTextContent('Compte connecté');
    expect(within(secretariatRow).getByRole('button', { name: 'Retirer secretariat@example.com' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Retirer/ })).toHaveLength(1);
  });

  it('only shows an administrator who is not the primary one what is open to the visitors', async () => {
    stubAdmins([primary, self]);
    renderPage();

    expect(
      await screen.findByText("Seul l'administrateur principal peut les ouvrir ou les fermer."),
    ).toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });

  it('lets the primary administrator change what is open to the visitors', async () => {
    stubAdmins([primary, self], { 'GET /me': () => Response.json({ email: 'Principal@example.com' }) });
    renderPage();
    expect(await screen.findByRole('switch', { name: 'Site public' })).toBeInTheDocument();
  });

  it('renames an administrator in place', async () => {
    const fetchMock = stubAdmins([primary, self, secretariat]);
    renderPage();

    const pencil = await screen.findByRole('button', { name: 'Modifier le nom de secretariat@example.com' });
    expect(screen.queryByRole('button', { name: 'Modifier le nom de principal@example.com' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Modifier le nom de admin@example.com' })).toBeInTheDocument();
    await userEvent.click(pencil);
    const field = screen.getByRole('textbox', { name: 'Nom affiché de secretariat@example.com' });
    expect(field).toHaveValue('Secrétariat');
    expect(field).toHaveFocus();
    await userEvent.clear(field);
    await userEvent.type(field, ' Accueil {Enter}');

    expect(await screen.findByRole('row', { name: /Accueil/ })).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Nom affiché de secretariat@example.com' })).not.toBeInTheDocument();
    const patch = fetchMock.mock.calls.map(([request]) => request).find((request) => request.method === 'PATCH');
    expect(await patch?.json()).toEqual({ name: 'Accueil' });
  });

  it('saves the name when leaving the field, and removes it when emptied', async () => {
    const fetchMock = stubAdmins([primary, self, secretariat]);
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Modifier le nom de secretariat@example.com' }));
    await userEvent.clear(screen.getByRole('textbox', { name: 'Nom affiché de secretariat@example.com' }));
    await userEvent.click(screen.getByRole('heading', { name: 'Administrateurs' }));

    expect(
      await screen.findByRole('button', { name: 'Modifier le nom de secretariat@example.com' }),
    ).toBeInTheDocument();
    expect(screen.queryByText('Secrétariat')).not.toBeInTheDocument();
    const patch = fetchMock.mock.calls.map(([request]) => request).find((request) => request.method === 'PATCH');
    expect(await patch?.json()).toEqual({});
  });

  it('cancels the new name with Escape', async () => {
    const fetchMock = stubAdmins([primary, self, secretariat]);
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Modifier le nom de secretariat@example.com' }));
    await userEvent.type(
      screen.getByRole('textbox', { name: 'Nom affiché de secretariat@example.com' }),
      ' bis{Escape}',
    );

    expect(screen.queryByRole('textbox', { name: 'Nom affiché de secretariat@example.com' })).not.toBeInTheDocument();
    expect(screen.getByText('Secrétariat')).toBeInTheDocument();
    expect(sentRequests(fetchMock).some((request) => request.startsWith('PATCH'))).toBe(false);
  });

  it('keeps the new name to try again when it could not be saved', async () => {
    stubAdmins([primary, self, secretariat], {
      'PATCH /admins/secretariat%40example.com': () => new Response(null, { status: 500 }),
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Modifier le nom de secretariat@example.com' }));
    await userEvent.type(
      screen.getByRole('textbox', { name: 'Nom affiché de secretariat@example.com' }),
      ' bis{Enter}',
    );

    expect(await screen.findByRole('alert')).toHaveTextContent("Le nom n'a pas pu être enregistré. Réessayez.");
    expect(screen.getByRole('textbox', { name: 'Nom affiché de secretariat@example.com' })).toHaveValue(
      'Secrétariat bis',
    );
  });

  it('removes an administrator after confirmation', async () => {
    const fetchMock = stubAdmins([primary, self, secretariat]);
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Retirer secretariat@example.com' }));
    const dialog = screen.getByRole('dialog', { name: 'Retirer cet administrateur ?' });
    expect(dialog).toHaveTextContent('secretariat@example.com ne pourra plus se connecter.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Retirer' }));

    expect(await screen.findByRole('row', { name: /admin@example.com/ })).toBeInTheDocument();
    expect(screen.queryByText('secretariat@example.com')).not.toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(sentRequests(fetchMock)).toContain('DELETE /api/admins/secretariat%40example.com');
  });

  it('keeps the administrator when the removal is cancelled', async () => {
    const fetchMock = stubAdmins([primary, self, secretariat]);
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Retirer secretariat@example.com' }));
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByText('secretariat@example.com')).toBeInTheDocument();
    expect(sentRequests(fetchMock)).not.toContain('DELETE /api/admins/secretariat%40example.com');
  });

  it('tells when the removal failed', async () => {
    stubAdmins([primary, self, secretariat], {
      'DELETE /admins/secretariat%40example.com': () => new Response(null, { status: 500 }),
    });
    renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Retirer secretariat@example.com' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Retirer' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      "Le retrait n'a pas abouti. Réessayez.",
    );
  });

  it('adds an administrator', async () => {
    let admins = [primary, self];
    const fetchMock = stubApi({
      'GET /me': () => Response.json(signedInAdmin),
      'GET /admins': () => Response.json(admins),
      'GET /company-settings': () => Response.json({}),
      'GET /site-opening': () => Response.json({ publicSite: false, customerAccount: false }),
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
      'GET /customer-nearness': () => Response.json(defaultCustomerNearness),
      'GET /route-settings': () => Response.json({}),
      'POST /admins': () => {
        admins = [...admins, secretariat];
        return Response.json(secretariat, { status: 201 });
      },
    });
    renderPage();

    await userEvent.type(await screen.findByLabelText('Adresse Gmail *'), ' Secretariat@Example.com ');
    await userEvent.type(screen.getByLabelText('Nom affiché'), 'Secrétariat');
    await userEvent.click(screen.getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      'secretariat@example.com peut maintenant se connecter.',
    );
    expect(await screen.findByText('secretariat@example.com')).toBeInTheDocument();
    expect(screen.getByLabelText('Adresse Gmail *')).toHaveValue('');
    expect(screen.getByLabelText('Nom affiché')).toHaveValue('');
    const post = fetchMock.mock.calls.map(([request]) => request).find((request) => request.method === 'POST');
    expect(await post?.json()).toEqual({ email: 'secretariat@example.com', name: 'Secrétariat' });
  });

  it('greys out the button until the address is valid', async () => {
    const fetchMock = stubAdmins([primary, self]);
    renderPage();

    const button = await screen.findByRole('button', { name: 'Ajouter' });
    expect(button).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Adresse Gmail *'), 'secretariat@example');
    expect(button).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Adresse Gmail *'), '{Enter}');
    expect(sentRequests(fetchMock)).not.toContain('POST /api/admins');

    await userEvent.type(screen.getByLabelText('Adresse Gmail *'), '.com');
    expect(button).toBeEnabled();
  });

  it('tells when the server refuses the address', async () => {
    stubAdmins([primary, self], { 'POST /admins': () => new Response(null, { status: 400 }) });
    renderPage();

    await userEvent.type(await screen.findByLabelText('Adresse Gmail *'), 'secretariat@example.com');
    await userEvent.click(screen.getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Saisissez une adresse e-mail valide, par exemple prenom.nom@gmail.com.',
    );
    expect(screen.getByLabelText('Adresse Gmail *')).toHaveAttribute('aria-invalid', 'true');
  });

  it('tells when the account is already an administrator', async () => {
    stubAdmins([primary, self], { 'POST /admins': () => new Response(null, { status: 409 }) });
    renderPage();

    await userEvent.type(await screen.findByLabelText('Adresse Gmail *'), 'admin@example.com');
    await userEvent.click(screen.getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ce compte est déjà administrateur.');
    expect(screen.getByLabelText('Adresse Gmail *')).toHaveValue('admin@example.com');
  });
});
