import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Marker } from 'leaflet';
import { describe, expect, it, vi } from 'vitest';
import { RouteMap } from './RouteMap';

describe('RouteMap', () => {
  it('shows the departure and each customer numbered, and tells the one clicked', async () => {
    const onSelect = vi.fn();
    render(
      <RouteMap
        departure={{ latitude: 45.8992, longitude: 6.1294 }}
        stops={[
          { number: 1, label: '1 · Durand Camille', location: { latitude: 45.92, longitude: 6.14 } },
          { number: 3, label: '3 · Roux Inès', location: { latitude: 45.88, longitude: 6.32 } },
        ]}
        line={[
          [6.1294, 45.8992],
          [6.14, 45.92],
        ]}
        selected={3}
        onSelect={onSelect}
      />,
    );

    expect(screen.getByTitle('Départ')).toHaveTextContent('⌂');
    expect(screen.getByTitle('1 · Durand Camille')).toHaveTextContent('1');
    expect(screen.getByTitle('3 · Roux Inès').className).toMatch(/selected/);
    await userEvent.click(screen.getByTitle('1 · Durand Camille'));
    expect(onSelect).toHaveBeenCalledWith(1);
  });

  it('changes only the pins of the customers selected and unselected', () => {
    const departure = { latitude: 45.8992, longitude: 6.1294 };
    const stops = [
      { number: 1, label: '1 · Durand Camille', location: { latitude: 45.92, longitude: 6.14 } },
      { number: 2, label: '2 · Martin Léa', location: { latitude: 45.9, longitude: 6.2 } },
      { number: 3, label: '3 · Roux Inès', location: { latitude: 45.88, longitude: 6.32 } },
    ];
    const map = (selected: number | null) => (
      <RouteMap departure={departure} stops={stops} line={undefined} selected={selected} onSelect={vi.fn()} />
    );
    const { rerender } = render(map(1));
    const setIcon = vi.spyOn(Marker.prototype, 'setIcon');

    rerender(map(2));

    expect(setIcon).toHaveBeenCalledTimes(2);
    expect(screen.getByTitle('2 · Martin Léa').className).toMatch(/selected/);
    expect(screen.getByTitle('1 · Durand Camille').className).not.toMatch(/selected/);
    setIcon.mockRestore();
  });
});
