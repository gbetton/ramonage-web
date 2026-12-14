import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { WeekPicker } from './WeekPicker';

// Thursday 10 December 2026, in the week of Monday 7.
const today = new Date(2026, 11, 10);

function renderPicker(monday: Date, active?: Date, onPick = vi.fn()) {
  render(<WeekPicker monday={monday} today={today} active={active} label="7–12 déc." onPick={onPick} />);
  return onPick;
}

describe('WeekPicker', () => {
  it('opens the month of the week shown, with the week highlighted and today marked', async () => {
    renderPicker(new Date(2026, 11, 7));
    const label = screen.getByRole('button', { name: '7–12 déc.' });
    expect(label).toHaveAttribute('aria-expanded', 'false');

    await userEvent.click(label);

    expect(label).toHaveAttribute('aria-expanded', 'true');
    const dialog = screen.getByRole('dialog', { name: 'Choisir une date' });
    expect(within(dialog).getByText('Décembre 2026')).toBeInTheDocument();
    // The whole weeks of the month, from Monday 30 November to Sunday 3 January.
    expect(within(dialog).getByRole('button', { name: 'lundi 30 novembre 2026' })).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'dimanche 3 janvier 2027' })).toBeDisabled();
    expect(within(dialog).getByRole('button', { name: 'jeudi 10 décembre 2026' })).toHaveAttribute(
      'aria-current',
      'date',
    );
    // Without a day chosen, the focus goes to the Monday of the week shown.
    expect(within(dialog).getByRole('button', { name: 'lundi 7 décembre 2026' })).toHaveFocus();
  });

  it('gives the day chosen, and closes', async () => {
    const onPick = renderPicker(new Date(2026, 11, 7));
    await userEvent.click(screen.getByRole('button', { name: '7–12 déc.' }));
    await userEvent.click(screen.getByRole('button', { name: 'Mois suivant' }));
    expect(screen.getByText('Janvier 2027')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'mercredi 13 janvier 2027' }));

    expect(onPick).toHaveBeenCalledWith(new Date(2027, 0, 13));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '7–12 déc.' })).toHaveFocus();
  });

  it('shows the day chosen pressed, and focuses it', async () => {
    renderPicker(new Date(2026, 11, 14), new Date(2026, 11, 17));
    await userEvent.click(screen.getByRole('button', { name: '7–12 déc.' }));

    const chosen = screen.getByRole('button', { name: 'jeudi 17 décembre 2026' });
    expect(chosen).toHaveAttribute('aria-pressed', 'true');
    expect(chosen).toHaveFocus();
  });

  it('closes on Escape, giving the focus back to the label, and on a click outside', async () => {
    renderPicker(new Date(2026, 11, 7));
    const label = screen.getByRole('button', { name: '7–12 déc.' });
    await userEvent.click(label);

    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(label).toHaveFocus();

    await userEvent.click(label);
    await userEvent.click(document.body);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
