import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmDialog } from './ConfirmDialog';

function renderDialog(props: Partial<Parameters<typeof ConfirmDialog>[0]> = {}) {
  const onConfirm = vi.fn();
  const onCancel = vi.fn();
  const view = render(
    <ConfirmDialog
      open
      title="Retirer ce compte ?"
      confirmLabel="Retirer"
      onConfirm={onConfirm}
      onCancel={onCancel}
      {...props}
    >
      Ce compte ne pourra plus se connecter.
    </ConfirmDialog>,
  );
  return { onConfirm, onCancel, ...view };
}

describe('ConfirmDialog', () => {
  it('asks for confirmation', async () => {
    const { onConfirm, onCancel } = renderDialog();

    const dialog = screen.getByRole('dialog', { name: 'Retirer ce compte ?' });
    expect(dialog).toHaveTextContent('Ce compte ne pourra plus se connecter.');
    await userEvent.click(screen.getByRole('button', { name: 'Retirer' }));
    expect(onConfirm).toHaveBeenCalledOnce();
    expect(onCancel).not.toHaveBeenCalled();
  });

  it('can be cancelled', async () => {
    const { onConfirm, onCancel } = renderDialog();

    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(onCancel).toHaveBeenCalledOnce();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('is hidden when closed', () => {
    renderDialog({ open: false });

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('shows why the action failed, and waits while it runs', () => {
    renderDialog({ error: 'Le retrait a échoué.', pending: true });

    expect(screen.getByRole('alert')).toHaveTextContent('Le retrait a échoué.');
    expect(screen.getByRole('button', { name: 'Retirer' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Annuler' })).toBeDisabled();
  });
});
