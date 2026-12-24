import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { TownInput } from './TownInput';

function Field() {
  const [value, setValue] = useState('');
  return (
    <>
      <label htmlFor="town">Commune</label>
      <TownInput id="town" value={value} onChange={setValue} maxLength={100} invalid={false} describedBy={undefined} />
    </>
  );
}

function renderField(towns: ApiResponses[string]) {
  const fetchMock = stubApi({ 'GET /towns': towns });
  renderRoutes([{ path: '/', element: <Field /> }], '/');
  return { fetchMock, field: screen.getByRole('combobox', { name: 'Commune' }) };
}

describe('TownInput', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('suggests towns while typing, told apart by their department', async () => {
    const { fetchMock, field } = renderField(() =>
      Response.json([
        { label: 'Saint-Pierre (67)', name: 'Saint-Pierre', department: '67' },
        { label: 'Saint-Pierre (39)', name: 'Saint-Pierre', department: '39' },
      ]),
    );

    await userEvent.type(field, 'saint-pi');
    expect(await screen.findByRole('listbox', { name: 'Suggestions de commune' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('option', { name: 'Saint-Pierre (39)' }));

    expect(field).toHaveValue('Saint-Pierre (39)');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams.get('q'))).toContain('saint-pi');
  });

  it.each([
    ['the service fails', 502],
    ['there were too many searches', 429],
  ])('lets any town be typed when %s', async (_, status) => {
    const { fetchMock, field } = renderField(() => new Response(null, { status }));

    await userEvent.type(field, 'Les Granges');
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalled();
    });

    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(field).toHaveValue('Les Granges');
  });
});
