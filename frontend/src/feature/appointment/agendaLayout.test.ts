import { describe, expect, it } from 'vitest';
import { layOut } from './agendaLayout';

const monday = new Date(2026, 11, 7);

function at(day: number, hours: number, minutes = 0, durationMinutes = 60, id = `${String(day)}-${String(hours)}`) {
  return { id, startsAt: new Date(2026, 11, day, hours, minutes).toISOString(), durationMinutes };
}

describe('layOut', () => {
  it('shows Monday to Saturday from 8 h to 19 h, each appointment in its day', () => {
    const { days, columns, firstHour, lastHour } = layOut(monday, [at(7, 9), at(8, 14, 30, 90)]);

    expect(days).toHaveLength(6);
    expect([firstHour, lastHour]).toEqual([8, 19]);
    expect(columns[0]?.placed.map(({ start, end, lane, lanes }) => ({ start, end, lane, lanes }))).toEqual([
      { start: 540, end: 600, lane: 0, lanes: 1 },
    ]);
    expect(columns[1]?.placed[0]).toMatchObject({ start: 870, end: 960 });
    expect(columns[2]?.placed).toEqual([]);
  });

  it('adds Sunday and widens the hours to show every appointment', () => {
    const { days, firstHour, lastHour } = layOut(monday, [at(13, 7, 30), at(9, 19, 0, 75)]);

    expect(days).toHaveLength(7);
    expect([firstHour, lastHour]).toEqual([7, 21]);
  });

  it('cuts an appointment at the end of its day', () => {
    const { columns, lastHour } = layOut(monday, [at(7, 23, 0, 120)]);

    expect(columns[0]?.placed[0]).toMatchObject({ start: 1380, end: 1440 });
    expect(lastHour).toBe(24);
  });

  it('puts overlapping appointments side by side, and the others full width', () => {
    const { columns } = layOut(monday, [
      at(7, 9, 0, 120, 'long'),
      at(7, 9, 30, 30, 'second'),
      at(7, 10, 0, 30, 'third'),
      at(7, 14, 0, 60, 'alone'),
    ]);

    expect(columns[0]?.placed.map(({ appointment, lane, lanes }) => [appointment.id, lane, lanes])).toEqual([
      ['long', 0, 2],
      ['second', 1, 2],
      ['third', 1, 2],
      ['alone', 0, 1],
    ]);
  });
});
