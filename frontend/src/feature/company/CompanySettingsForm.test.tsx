import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { CompanySettingsForm } from './CompanySettingsForm';

function renderForm() {
  renderRoutes([{ path: '/', element: <CompanySettingsForm /> }], '/');
  return within(screen.getByRole('region', { name: "Coordonnées de l'entreprise" }));
}

const findEmail = (card: ReturnType<typeof renderForm>) =>
  card.findByRole('textbox', { name: 'Adresse e-mail de contact' });
const findPhone = (card: ReturnType<typeof renderForm>) => card.findByRole('textbox', { name: 'Numéro de téléphone' });

function sentSettings(fetchMock: ReturnType<typeof stubApi>) {
  return fetchMock.mock.calls.find(([request]) => request.method === 'PUT')?.[0].json() as Promise<unknown> | undefined;
}

describe('CompanySettingsForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('saves the number, with the spaces added while it is typed', async () => {
    const fetchMock = stubApi({
      'GET /company-settings': () => Response.json({}),
      'PUT /company-settings': async (request) => Response.json(await request.clone().json()),
    });
    const card = renderForm();

    const phone = await findPhone(card);
    expect(phone).toHaveAccessibleDescription(/Laissez vide pour ne rien afficher/);
    const submit = card.getByRole('button', { name: 'Enregistrer' });
    expect(submit).toBeDisabled();
    await userEvent.type(phone, '0639981234');
    await userEvent.click(submit);

    expect(await card.findByRole('status')).toHaveTextContent('Coordonnées enregistrées.');
    expect(phone).toHaveValue('06 39 98 12 34');
    expect(submit).toBeDisabled();
    expect(await sentSettings(fetchMock)).toEqual({ phone: '06 39 98 12 34' });
  });

  it('removes the number emptied', async () => {
    const fetchMock = stubApi({
      'GET /company-settings': () => Response.json({ phone: '06 39 98 12 34' }),
      'PUT /company-settings': () => Response.json({}),
    });
    const card = renderForm();

    const phone = await findPhone(card);
    expect(phone).toHaveValue('06 39 98 12 34');
    await userEvent.clear(phone);
    await userEvent.click(card.getByRole('button', { name: 'Enregistrer' }));

    await card.findByRole('status');
    expect(await sentSettings(fetchMock)).toEqual({});
  });

  it('does not send an incomplete number', async () => {
    const fetchMock = stubApi({ 'GET /company-settings': () => Response.json({}) });
    const card = renderForm();

    const phone = await findPhone(card);
    await userEvent.type(phone, '06 39 98{Enter}');

    expect(card.getByText(/^Saisissez le numéro au format 06 12 34 56 78/)).toBeInTheDocument();
    expect(phone).toHaveAttribute('aria-invalid', 'true');
    expect(sentSettings(fetchMock)).toBeUndefined();

    await userEvent.type(phone, '1');
    expect(card.queryByText(/^Saisissez le numéro/)).not.toBeInTheDocument();
  });

  it('saves the address in its stored form, with the number kept', async () => {
    const fetchMock = stubApi({
      'GET /company-settings': () => Response.json({ phone: '06 39 98 12 34' }),
      'PUT /company-settings': () => Response.json({ phone: '06 39 98 12 34', email: 'contact@example.com' }),
    });
    const card = renderForm();

    const email = await findEmail(card);
    expect(email).toHaveAccessibleDescription(/Affichée dans la politique de confidentialité, l'espace client/);
    await userEvent.type(email, 'Contact@Example.com{Enter}');

    expect(await card.findByRole('status')).toHaveTextContent('Coordonnées enregistrées.');
    expect(email).toHaveValue('contact@example.com');
    expect(card.getByRole('button', { name: 'Enregistrer' })).toBeDisabled();
    expect(await sentSettings(fetchMock)).toEqual({ phone: '06 39 98 12 34', email: 'Contact@Example.com' });
  });

  it('does not send an address that is not valid', async () => {
    const fetchMock = stubApi({ 'GET /company-settings': () => Response.json({}) });
    const card = renderForm();

    const email = await findEmail(card);
    await userEvent.type(email, 'contact@example{Enter}');

    expect(email).toHaveAccessibleDescription(/^Saisissez une adresse comme nom@exemple.fr/);
    expect(email).toHaveFocus();
    expect(sentSettings(fetchMock)).toBeUndefined();
  });

  it('tells when the number could not be saved', async () => {
    stubApi({
      'GET /company-settings': () => Response.json({}),
      'PUT /company-settings': () => new Response(null, { status: 500 }),
    });
    const card = renderForm();

    await userEvent.type(await findPhone(card), '0639981234{Enter}');

    expect(await card.findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
  });

  it('tells when the settings could not be loaded', async () => {
    stubApi({});
    const card = renderForm();

    expect(await card.findByRole('alert')).toHaveTextContent(
      "Les coordonnées n'ont pas pu être chargées. Rechargez la page.",
    );
  });
});
