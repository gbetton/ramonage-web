import { fireEvent, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { NearnessSlider } from './NearnessSlider';

function renderSlider(value: number, onChange = vi.fn()) {
  renderRoutes([{ path: '/', element: <NearnessSlider id="nearness" value={value} onChange={onChange} /> }], '/');
  return onChange;
}

describe('NearnessSlider', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('goes from 10 to 60 km by tens', () => {
    stubApi({ 'GET /planning-settings': () => Response.json(defaultPlanningSettings) });
    const onChange = renderSlider(10);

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

  it('counts in minutes when the driving time is shown', async () => {
    stubApi({ 'GET /planning-settings': () => Response.json({ travel: 'time' }) });
    renderSlider(20);

    expect(await screen.findByText('20 min')).toBeInTheDocument();
    expect(screen.getByRole('slider')).toHaveAttribute('aria-valuetext', '20 min');
  });
});
