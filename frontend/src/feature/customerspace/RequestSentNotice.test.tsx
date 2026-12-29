import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NOTICE_MS, RequestSentNotice } from './RequestSentNotice';

describe('RequestSentNotice', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it('says that the request is sent, then goes away by itself', () => {
    render(<RequestSentNotice />);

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
