import { describe, expect, it } from 'vitest';
import { appointmentsPath, savedAppointmentPath } from './appointmentPaths';

describe('appointmentPaths', () => {
  it('puts the week and the appointment in the address', () => {
    expect(appointmentsPath()).toBe('/rendez-vous');
    expect(appointmentsPath({ week: '2026-12-07' })).toBe('/rendez-vous?semaine=2026-12-07');
    expect(appointmentsPath({ week: '2026-12-07', id: 'a1' })).toBe('/rendez-vous?semaine=2026-12-07&rdv=a1');
    expect(savedAppointmentPath({ id: 'a1', startsAt: '2026-12-10T13:00:00Z' })).toBe(
      '/rendez-vous?semaine=2026-12-07&rdv=a1',
    );
  });
});
