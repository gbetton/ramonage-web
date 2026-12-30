import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NOTICE_MS, PassingNotice } from './PassingNotice';

describe('PassingNotice', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('says what is done, then goes away by itself', () => {
    render(<PassingNotice>Votre demande est envoyée.</PassingNotice>);

    act(() => {
      vi.advanceTimersByTime(NOTICE_MS - 1);
    });
    expect(screen.getByRole('status')).toHaveTextContent('Votre demande est envoyée.');

    act(() => {
      vi.advanceTimersByTime(1);
    });
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });
});
