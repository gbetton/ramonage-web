import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { formFields } from './formFields';

type Field = 'date' | 'start';

function fieldsOf(found: Partial<Record<Field, string>>, shown: Partial<Record<Field, string>>) {
  return formFields({
    formId: 'f',
    order: ['date', 'start'] as const,
    found,
    shown,
    message: (error: string) => `error ${error}`,
    errorClassName: 'error',
  });
}

function Form({ fields }: { fields: ReturnType<typeof fieldsOf> }) {
  return (
    <form>
      <input aria-label="date" {...fields.described('date')} />
      {fields.errorMessage('date')}
      <input aria-label="start" {...fields.described('start')} />
      {fields.errorMessage('start')}
    </form>
  );
}

describe('formFields', () => {
  it('links a field to its error text when the error is shown', () => {
    render(<Form fields={fieldsOf({ start: 'missing' }, { start: 'missing' })} />);

    const start = screen.getByRole('textbox', { name: 'start' });
    expect(start).toHaveAttribute('id', 'f-start');
    expect(start).toHaveAttribute('aria-invalid', 'true');
    expect(start).toHaveAccessibleDescription('error missing');
    expect(screen.getByText('error missing')).toHaveClass('error');
    expect(screen.getByRole('textbox', { name: 'date' })).toHaveAttribute('aria-invalid', 'false');
  });

  it('hides an error found but not shown yet', () => {
    render(<Form fields={fieldsOf({ start: 'missing' }, {})} />);

    expect(screen.getByRole('textbox', { name: 'start' })).not.toHaveAccessibleDescription();
    expect(screen.queryByText('error missing')).not.toBeInTheDocument();
  });

  it('puts the focus on the first field in error, in the order of the form', () => {
    const fields = fieldsOf({ start: 'missing', date: 'invalid' }, {});
    render(<Form fields={fields} />);

    expect(fields.focusFirstInvalid()).toBe(true);
    expect(screen.getByRole('textbox', { name: 'date' })).toHaveFocus();
  });

  it('tells that no field is in error', () => {
    expect(fieldsOf({}, {}).focusFirstInvalid()).toBe(false);
  });
});
