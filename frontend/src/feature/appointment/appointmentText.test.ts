import { describe, expect, it } from 'vitest';
import i18n from '../../i18n/i18n';
import {
  dateAndTime,
  dayTitle,
  durationText,
  hoursText,
  shortDateText,
  shortWeekday,
  timeText,
  townOf,
  travelTimeText,
  weekText,
} from './appointmentText';

const t = i18n.t.bind(i18n);

describe('appointmentText', () => {
  it('writes the days', () => {
    expect(shortWeekday(new Date(2026, 11, 7))).toBe('lun.');
    expect(dayTitle(new Date(2026, 11, 7))).toBe('Lundi 7 décembre');
  });

  it('writes the times and durations', () => {
    expect(hoursText(t, 8)).toBe('8 h');
    expect(timeText(t, new Date(2026, 11, 7, 9, 5))).toBe('9 h 05');
    expect(timeText(t, new Date(2026, 11, 7, 14))).toBe('14 h');
    expect(durationText(t, 45)).toBe('45 min');
    expect(durationText(t, 60)).toBe('1 h');
    expect(durationText(t, 90)).toBe('1 h 30');
    expect(dateAndTime(t, new Date(2026, 11, 10, 9))).toBe('jeu. 10 déc. 2026, 9 h');
    expect(shortDateText(new Date(2026, 11, 10, 9))).toBe('jeu. 10 déc. 2026');
  });

  it('writes a driving time in minutes under an hour, then in hours and minutes', () => {
    expect(travelTimeText(t, 10)).toBe('1 min');
    expect(travelTimeText(t, 1724)).toBe('29 min');
    expect(travelTimeText(t, 3600)).toBe('1 h');
    expect(travelTimeText(t, 3900)).toBe('1 h 05');
  });

  it('writes the week, with the months and years only when they differ', () => {
    expect(weekText(t, new Date(2026, 11, 7), new Date(2026, 11, 12))).toBe('Semaine du 7 au 12 décembre 2026');
    expect(weekText(t, new Date(2026, 10, 30), new Date(2026, 11, 5))).toBe(
      'Semaine du 30 novembre au 5 décembre 2026',
    );
    expect(weekText(t, new Date(2026, 11, 28), new Date(2027, 0, 2))).toBe(
      'Semaine du 28 décembre 2026 au 2 janvier 2027',
    );
  });

  it('finds the town of an address', () => {
    expect(townOf('12 Rue des Lilas 74000 Annecy')).toBe('Annecy');
    expect(townOf("8 Place de l'Église 74150 Rumilly ")).toBe('Rumilly');
    expect(townOf('Lieu-dit Les Granges')).toBe('Lieu-dit Les Granges');
  });
});
