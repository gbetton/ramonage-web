import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { NearnessSlider } from './NearnessSlider';

describe('NearnessSlider', () => {
  it('goes from 10 to 60 km by tens', () => {
    const onChange = vi.fn();
    render(<NearnessSlider id="nearness" travel="distance" value={10} onChange={onChange} />);

    const slider = screen.getByRole('slider', { name: "Proche jusqu'à" });
    expect(slider).toHaveAttribute('min', '10');
    expect(slider).toHaveAttribute('max', '60');
    expect(slider).toHaveAttribute('step', '10');
    expect(slider).toHaveAttribute('aria-valuetext', '10 km');
    // A tick under each step, with the values at both ends only.
    const ticks = slider.nextElementSibling;
    expect(ticks?.children).toHaveLength(6);
    expect([...(ticks?.children ?? [])].map((tick) => tick.textContent)).toEqual(['10', '', '', '', '', '60']);
    fireEvent.change(slider, { target: { value: '40' } });
    expect(onChange).toHaveBeenCalledWith(40);
  });

  it('counts in minutes for a driving time', () => {
    render(<NearnessSlider id="nearness" travel="time" value={20} onChange={vi.fn()} />);

    expect(screen.getByText('20 min')).toBeInTheDocument();
    expect(screen.getByRole('slider')).toHaveAttribute('aria-valuetext', '20 min');
  });
});
