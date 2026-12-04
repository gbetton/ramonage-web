import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubApi } from '../../test/api';
import { AddressInput } from './AddressInput';

const suggestions = [
  { label: '12 Rue des Lilas 74000 Annecy', street: '12 Rue des Lilas', postcode: '74000', city: 'Annecy' },
  { label: '12 Rue des Lilas 73000 Chambéry', street: '12 Rue des Lilas', postcode: '73000', city: 'Chambéry' },
];

function Field() {
  const [value, setValue] = useState('');
  return (
    <>
      <label htmlFor="address">Adresse</label>
      <AddressInput
        id="address"
        value={value}
        onChange={setValue}
        maxLength={300}
        invalid={false}
        describedBy={undefined}
      />
    </>
  );
}

function renderField() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <Field />
    </QueryClientProvider>,
  );
  return screen.getByRole('combobox', { name: 'Adresse' });
}

describe('AddressInput', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('suggests addresses while typing, and picks one with a click', async () => {
    const fetchMock = stubApi({ 'GET /addresses': () => Response.json(suggestions) });
    const field = renderField();

    await userEvent.type(field, '12 rue des li');

    const list = await screen.findByRole('listbox', { name: "Suggestions d'adresse" });
    expect(list).toHaveTextContent('12 Rue des Lilas 74000 Annecy');
    expect(screen.getByText('Suggestions de la Base Adresse Nationale')).toBeInTheDocument();
    expect(field).toHaveAttribute('aria-expanded', 'true');
    await userEvent.click(screen.getByRole('option', { name: /73000 Chambéry/ }));

    expect(field).toHaveValue('12 Rue des Lilas 73000 Chambéry');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    const asked = fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams.get('q'));
    expect(asked).toContain('12 rue des li');
    // Only once the typing paused, not for every key.
    expect(asked.length).toBeLessThan(3);
  });

  it('keeps the suggestions shown while those of the new text are on their way', async () => {
    let answerSecond: (() => void) | undefined;
    const fetchMock = stubApi({
      'GET /addresses': (request) =>
        new URL(request.url).searchParams.get('q') === '12 rue'
          ? Response.json(suggestions)
          : new Promise<Response>((resolve) => {
              answerSecond = () => {
                resolve(Response.json(suggestions.slice(1)));
              };
            }),
    });
    const field = renderField();

    await userEvent.type(field, '12 rue');
    await screen.findByRole('listbox');
    await userEvent.type(field, ' des');
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    expect(screen.getAllByRole('option')).toHaveLength(2);
    answerSecond?.();
    await vi.waitFor(() => {
      expect(screen.getAllByRole('option')).toHaveLength(1);
    });
    await userEvent.clear(field);
    await userEvent.type(field, '12');
    await vi.waitFor(() => {
      expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    });
  });

  it('picks a suggestion with the keyboard', async () => {
    stubApi({ 'GET /addresses': () => Response.json(suggestions) });
    const field = renderField();

    await userEvent.type(field, '12 rue des li');
    await screen.findByRole('listbox');
    await userEvent.keyboard('{ArrowDown}{ArrowDown}');
    expect(screen.getByRole('option', { name: /73000 Chambéry/ })).toHaveAttribute('aria-selected', 'true');
    await userEvent.keyboard('{ArrowUp}{Enter}');

    expect(field).toHaveValue('12 Rue des Lilas 74000 Annecy');
  });

  it('closes the suggestions with Escape, and keeps what was typed', async () => {
    stubApi({ 'GET /addresses': () => Response.json(suggestions) });
    const field = renderField();

    await userEvent.type(field, '12 rue des li');
    await screen.findByRole('listbox');
    await userEvent.keyboard('{Escape}');

    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(field).toHaveValue('12 rue des li');
  });

  it('asks nothing for less than 3 characters, and lets any address be typed when the service fails', async () => {
    const fetchMock = stubApi({ 'GET /addresses': () => new Response(null, { status: 502 }) });
    const field = renderField();

    await userEvent.type(field, '12');
    await new Promise((resolve) => setTimeout(resolve, 400));
    expect(fetchMock).not.toHaveBeenCalled();

    await userEvent.type(field, ' chemin des Vignes, Lieu-dit Les Granges');
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalled();
    });
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    expect(field).toHaveValue('12 chemin des Vignes, Lieu-dit Les Granges');
  });
});
