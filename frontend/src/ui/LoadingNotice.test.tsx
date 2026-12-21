import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LoadingNotice } from './LoadingNotice';

function wait(ms: number) {
  act(() => {
    vi.advanceTimersByTime(ms);
  });
}

describe('LoadingNotice', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('tells after 3 seconds that the server is waking up, until the answer comes', () => {
    const { rerender } = render(<LoadingNotice loading />);
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');

    wait(3100);
    expect(screen.getByRole('status')).toHaveTextContent('Le serveur se réveille, encore quelques secondes.');

    rerender(<LoadingNotice loading={false} />);
    expect(screen.getByRole('status')).toBeEmptyDOMElement();
  });

  it('never tells it when the answer is fast, and counts each wait on its own', () => {
    const { rerender } = render(<LoadingNotice loading />);
    wait(2000);
    rerender(<LoadingNotice loading={false} />);
    wait(5000);
    expect(screen.getByRole('status')).toBeEmptyDOMElement();

    rerender(<LoadingNotice loading />);
    wait(2000);
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
  });
});
