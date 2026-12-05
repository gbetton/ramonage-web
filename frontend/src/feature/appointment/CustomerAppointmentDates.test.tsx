import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { CustomerAppointmentDates } from './CustomerAppointmentDates';
import { useDeleteAppointment } from './useAppointments';

const customerId = '11111111-1111-4111-8111-111111111111';
const next = { id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', startsAt: '2026-12-10T08:00:00Z' };

/** Deletes the next appointment, as the agenda does. */
function DeleteNext() {
  const deleteAppointment = useDeleteAppointment();
  return (
    <button
      type="button"
      onClick={() => {
        deleteAppointment.mutate(next.id);
      }}
    >
      Supprimer le prochain
    </button>
  );
}

function renderDates() {
  renderRoutes(
    [
      {
        path: '/',
        element: (
          <>
            <dl>
              <CustomerAppointmentDates customerId={customerId} linkClassName={undefined} />
            </dl>
            <DeleteNext />
          </>
        ),
      },
    ],
    '/',
  );
}

describe('CustomerAppointmentDates', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('follows the changes of the appointments', async () => {
    let deleted = false;
    stubApi({
      [`GET /customers/${customerId}/appointment-dates`]: () => Response.json(deleted ? {} : { next }),
      [`DELETE /appointments/${next.id}`]: () => {
        deleted = true;
        return new Response(null, { status: 204 });
      },
    });
    renderDates();

    expect(await screen.findByRole('link', { name: 'jeu. 10 déc. 2026, 9 h' })).toBeInTheDocument();
    expect(screen.getByText('Aucun')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Supprimer le prochain' }));

    await vi.waitFor(() => {
      expect(screen.getAllByText('Aucun')).toHaveLength(2);
    });
  });

  it('shows a dash while the dates are not available', async () => {
    stubApi({ [`GET /customers/${customerId}/appointment-dates`]: () => new Response(null, { status: 500 }) });
    renderDates();

    expect(screen.getAllByText('—')).toHaveLength(2);
    await vi.waitFor(() => {
      expect(screen.queryByText('Aucun')).not.toBeInTheDocument();
    });
  });
});
