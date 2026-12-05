import { describe, expect, it } from 'vitest';
import { freeHalfHours, layOut } from './agendaLayout';

const monday = new Date(2026, 11, 7);

function at(day: number, hours: number, minutes = 0, durationMinutes = 60, id = `${String(day)}-${String(hours)}`) {
  return { id, startsAt: new Date(2026, 11, day, hours, minutes).toISOString(), durationMinutes };
}

describe('layOut', () => {
  it('shows Monday to Saturday, each appointment in its day, from 8 h to 18 h until the working hours are known', () => {
    const { days, columns, firstHour, lastHour, pause } = layOut(monday, [at(7, 9), at(8, 14, 30, 90)]);

    expect(days).toHaveLength(6);
    expect([firstHour, lastHour]).toEqual([8, 18]);
    expect(pause).toBeNull();
    expect(columns[0]?.placed.map(({ start, end, lane, lanes }) => ({ start, end, lane, lanes }))).toEqual([
      { start: 540, end: 600, lane: 0, lanes: 1 },
    ]);
    expect(columns[1]?.placed[0]).toMatchObject({ start: 870, end: 960 });
    expect(columns[2]?.placed).toEqual([]);
  });

  it('shows the whole hours of the working day, and its break', () => {
    const hours = { morning: { start: '07:30', end: '12:00' }, afternoon: { start: '13:30', end: '17:30' } };

    expect(layOut(monday, [], hours)).toMatchObject({ firstHour: 7, lastHour: 18, pause: { start: 720, end: 810 } });
    // No break when the afternoon starts as the morning ends.
    expect(layOut(monday, [], { ...hours, afternoon: { start: '12:00', end: '17:30' } }).pause).toBeNull();
    // Widened for an appointment outside the working hours.
    expect(layOut(monday, [at(7, 19)], hours)).toMatchObject({ firstHour: 7, lastHour: 20 });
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

describe('freeHalfHours', () => {
  it('lists the half hours of the column that no appointment takes', () => {
    // 9 h to 10 h 30, and 11 h 30 to 12 h, from 8 h to 13 h.
    expect(
      freeHalfHours(
        [
          { start: 540, end: 630 },
          { start: 690, end: 720 },
        ],
        8,
        13,
      ),
    ).toEqual([480, 510, 630, 660, 720, 750]);
    expect(freeHalfHours([], 8, 9)).toEqual([480, 510]);
  });
});
