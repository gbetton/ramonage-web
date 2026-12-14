import { describe, expect, it } from 'vitest';
import { appointmentsPath, customerAppointmentsPath, savedAppointmentPath } from './appointmentPaths';

describe('appointmentPaths', () => {
  it('puts the week, the day chosen and the appointment in the address', () => {
    expect(appointmentsPath()).toBe('/rendez-vous');
    expect(appointmentsPath({ week: '2026-12-07' })).toBe('/rendez-vous?semaine=2026-12-07');
    expect(appointmentsPath({ week: '2026-12-07', id: 'a1' })).toBe('/rendez-vous?semaine=2026-12-07&rdv=a1');
    expect(appointmentsPath({ week: '2026-12-07', day: '2026-12-10', id: 'a1' })).toBe(
      '/rendez-vous?semaine=2026-12-07&jour=2026-12-10&rdv=a1',
    );
    expect(savedAppointmentPath({ id: 'a1', startsAt: '2026-12-10T13:00:00Z' })).toBe(
      '/rendez-vous?semaine=2026-12-07&rdv=a1',
    );
  });

  it('gives the page of the appointments of a customer', () => {
    expect(customerAppointmentsPath('c1')).toBe('/clients/c1/rendez-vous');
  });
});
