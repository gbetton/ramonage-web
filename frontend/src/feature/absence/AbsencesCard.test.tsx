import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { AbsencesCard } from './AbsencesCard';
import type { Absence, AbsenceDetails } from './useAbsences';

const training: Absence = { id: 'a1', date: '2026-12-10', start: '10:30', end: '11:30', text: 'Formation' };
const holiday: Absence = { id: 'a2', date: '2026-12-21', text: 'Congés' };

/** A back end with the given absences; the list follows the additions, changes and deletions. */
function stubAbsences(initial: Absence[], overrides: ApiResponses = {}) {
  let absences = initial;
  return stubApi({
    'GET /absences': () => Response.json(absences),
    'POST /absences': async (request) => {
      const created = { id: 'new', ...((await request.clone().json()) as AbsenceDetails) };
      absences = [...absences, created];
      return Response.json(created, { status: 201 });
    },
    'PUT /absences/a1': async (request) => {
      const changed = { id: 'a1', ...((await request.clone().json()) as AbsenceDetails) };
      absences = absences.map((absence) => (absence.id === 'a1' ? changed : absence));
      return Response.json(changed);
    },
    'DELETE /absences/a1': () => {
      absences = absences.filter((absence) => absence.id !== 'a1');
      return new Response(null, { status: 204 });
    },
    ...overrides,
  });
}

function renderCard() {
  renderRoutes([{ path: '/', element: <AbsencesCard /> }], '/');
}

async function sentBody(fetchMock: ReturnType<typeof stubApi>, method: string): Promise<unknown> {
  const call = fetchMock.mock.calls.find(([request]) => request.method === method);
  return call?.[0].json();
}

describe('AbsencesCard', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the absences to come, from today', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 8, 9, 0) });
    const fetchMock = stubAbsences([training, holiday]);
    renderCard();

    const rows = await screen.findAllByRole('row');
    expect(rows).toHaveLength(3);
    expect(within(rows[1] ?? document.body).getByText('jeu. 10 déc. 2026')).toBeInTheDocument();
    expect(within(rows[1] ?? document.body).getByText('10 h 30 – 11 h 30')).toBeInTheDocument();
    expect(within(rows[1] ?? document.body).getByText('Formation')).toBeInTheDocument();
    expect(within(rows[2] ?? document.body).getByText('Journée entière')).toBeInTheDocument();
    const url = new URL(fetchMock.mock.calls[0]?.[0].url ?? '');
    expect(url.searchParams.get('from')).toBe('2026-12-08');
    expect(url.searchParams.has('to')).toBe(false);
    vi.useRealTimers();
  });

  it('says when there is no absence to come', async () => {
    stubAbsences([]);
    renderCard();

    expect(await screen.findByText('Aucune absence à venir.')).toBeInTheDocument();
  });

  it('shows the form only once "+ Nouvelle absence" is clicked, then adds a whole day', async () => {
    const fetchMock = stubAbsences([]);
    renderCard();
    await screen.findByText('Aucune absence à venir.');

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: '+ Nouvelle absence' }));

    const dialog = screen.getByRole('dialog', { name: 'Nouvelle absence' });
    await userEvent.clear(within(dialog).getByLabelText('Date'));
    await userEvent.type(within(dialog).getByLabelText('Date'), '2026-12-21');
    await userEvent.type(within(dialog).getByLabelText('Texte'), 'Congés');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByText('Congés')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await sentBody(fetchMock, 'POST')).toEqual({ date: '2026-12-21', text: 'Congés' });
  });

  it('adds a slot once its start and end are chosen', async () => {
    const fetchMock = stubAbsences([]);
    renderCard();
    await userEvent.click(await screen.findByRole('button', { name: '+ Nouvelle absence' }));
    const dialog = screen.getByRole('dialog', { name: 'Nouvelle absence' });

    await userEvent.click(within(dialog).getByRole('radio', { name: 'Créneau' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Ajouter' }));
    expect(within(dialog).getByText('Choisissez le début.')).toBeInTheDocument();
    expect(within(dialog).getByText('Choisissez la fin.')).toBeInTheDocument();

    await userEvent.selectOptions(within(dialog).getByLabelText('Début'), '10:30');
    await userEvent.selectOptions(within(dialog).getByLabelText('Fin'), '11:30');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByText('10 h 30 – 11 h 30')).toBeInTheDocument();
    expect(await sentBody(fetchMock, 'POST')).toMatchObject({ start: '10:30', end: '11:30' });
  });

  it('changes an absence with the pencil', async () => {
    const fetchMock = stubAbsences([training]);
    renderCard();

    await userEvent.click(await screen.findByRole('button', { name: "Modifier l'absence du jeu. 10 déc. 2026" }));
    const dialog = screen.getByRole('dialog', { name: "Modifier l'absence" });
    expect(within(dialog).getByLabelText('Texte')).toHaveValue('Formation');
    expect(within(dialog).getByLabelText('Début')).toHaveValue('10:30');
    await userEvent.click(within(dialog).getByRole('radio', { name: 'Journée entière' }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByText('Journée entière')).toBeInTheDocument();
    expect(await sentBody(fetchMock, 'PUT')).toEqual({ date: '2026-12-10', text: 'Formation' });
  });

  it('deletes an absence after a confirmation', async () => {
    stubAbsences([training]);
    renderCard();

    await userEvent.click(await screen.findByRole('button', { name: "Supprimer l'absence du jeu. 10 déc. 2026" }));
    const dialog = screen.getByRole('dialog', { name: "Supprimer l'absence ?" });
    expect(
      within(dialog).getByText("L'absence du jeu. 10 déc. 2026 (10 h 30 – 11 h 30) sera supprimée."),
    ).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    expect(await screen.findByText('Aucune absence à venir.')).toBeInTheDocument();
  });

  it('tells when an absence cannot be saved', async () => {
    stubAbsences([], {
      'POST /absences': () => new Response(null, { status: 500 }),
    });
    renderCard();
    await userEvent.click(await screen.findByRole('button', { name: '+ Nouvelle absence' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Ajouter' }));

    expect(await screen.findByText("L'enregistrement n'a pas abouti. Réessayez.")).toBeInTheDocument();
  });

  it('tells when the list cannot be loaded', async () => {
    stubAbsences([], { 'GET /absences': () => new Response(null, { status: 500 }) });
    renderCard();

    expect(await screen.findByText("Les absences n'ont pas pu être chargées. Rechargez la page.")).toBeInTheDocument();
  });
});
