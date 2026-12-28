import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { PasswordInput } from './PasswordInput';

function Field() {
  const [value, setValue] = useState('');
  return (
    <>
      <label htmlFor="password">Mot de passe</label>
      <PasswordInput
        id="password"
        autoComplete="new-password"
        value={value}
        onChange={setValue}
        invalid={false}
        describedBy={undefined}
      />
    </>
  );
}

describe('PasswordInput', () => {
  it('hides what is typed, until the eye shows it', async () => {
    render(<Field />);
    const field = screen.getByLabelText('Mot de passe');
    await userEvent.type(field, 'Ramonage7');
    expect(field).toHaveAttribute('type', 'password');

    await userEvent.click(screen.getByRole('button', { name: 'Afficher le mot de passe' }));
    expect(field).toHaveAttribute('type', 'text');
    expect(field).toHaveValue('Ramonage7');

    await userEvent.click(screen.getByRole('button', { name: 'Masquer le mot de passe' }));
    expect(field).toHaveAttribute('type', 'password');
  });
});
