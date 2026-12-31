import { describe, expect, it } from 'vitest';
import { defaultWorkingHours as hours } from '../workinghours/workingHoursFixtures';
import {
  appointmentDetails,
  durationMinutes,
  emptyForm,
  formValues,
  isChanged,
  endAfter,
  endOptions,
  proposedEnd,
  startOptions,
  validateAppointment,
  type AppointmentFormValues,
} from './appointmentForm';
import type { Appointment } from './useAppointments';

const filled: AppointmentFormValues = {
  customerId: 'c1',
  customerSearch: 'Durand Camille',
  services: ['chimney-sweeping'],
  date: '2026-12-07',
  start: '14:00',
  end: '15:30',
  notes: ' Prévoir le hérisson. ',
};

describe('appointmentForm', () => {
  it('starts empty on the day, with the customer if known', () => {
    expect(emptyForm(new Date(2026, 11, 7))).toEqual({
      customerId: undefined,
      customerSearch: '',
      services: ['chimney-sweeping'],
      date: '2026-12-07',
      start: '',
      end: '',
      notes: '',
    });
    expect(emptyForm(new Date(2026, 11, 7), { id: 'c1', label: 'Durand Camille' })).toMatchObject({
      customerId: 'c1',
      customerSearch: 'Durand Camille',
    });
  });

  it('fills the form of an appointment', () => {
    const appointment: Appointment = {
      id: 'a1',
      customer: {
        id: 'c1',
        lastName: 'Durand',
        phone: '06 12 34 56 78',
        address: '12 Rue des Lilas 74000 Annecy',
        hasEmail: true,
      },
      startsAt: '2026-12-07T13:00:00Z',
      durationMinutes: 90,
      services: ['chimney-sweeping'],
    };
    expect(formValues(appointment, 'Durand')).toEqual({ ...filled, customerSearch: 'Durand', notes: '' });
  });

  it('gives the duration, or null without a positive one', () => {
    expect(durationMinutes(filled)).toBe(90);
    expect(durationMinutes({ ...filled, end: '14:00' })).toBeNull();
    expect(durationMinutes({ ...filled, start: '' })).toBeNull();
  });

  it('proposes an end once the services are done, within the period of the start', () => {
    expect(proposedEnd(hours, '09:30', 60)).toBe('10:30');
    expect(proposedEnd(hours, '11:30', 60)).toBe('12:00');
    expect(proposedEnd(hours, '17:30', 60)).toBe('18:00');
    expect(proposedEnd(hours, '', 60)).toBe('');
    expect(proposedEnd(hours, '08:30', 180)).toBe('11:30');
    expect(proposedEnd(hours, '10:30', 180)).toBe('12:00');
    // Outside the working hours, until the end of the day.
    expect(proposedEnd(hours, '22:30', 60)).toBe('23:30');
    expect(proposedEnd(hours, '23:30', 60)).toBe('');
    expect(proposedEnd(undefined, '09:00', 60)).toBe('10:00');
  });

  it('keeps the end chosen while it can still end the appointment', () => {
    expect(endAfter(hours, '09:00', 60, '11:00')).toBe('11:00');
    expect(endAfter(hours, '11:00', 60, '11:00')).toBe('12:00');
    expect(endAfter(hours, '09:00', 60, undefined)).toBe('10:00');
    // Never across the break.
    expect(endAfter(hours, '10:00', 60, '14:00')).toBe('11:00');
  });

  it('offers the starts of the morning and of the afternoon, every 30 minutes, and keeps an older time', () => {
    const starts = startOptions(hours, '');
    expect(starts.slice(0, 3)).toEqual(['08:00', '08:30', '09:00']);
    expect(starts).toContain('11:30');
    expect(starts).not.toContain('12:00');
    expect(starts).not.toContain('12:30');
    expect(starts).toContain('13:00');
    expect(starts.at(-1)).toBe('17:30');
    expect(starts).toHaveLength(18);
    expect(startOptions(hours, '19:00').at(-1)).toBe('19:00');
    expect(startOptions(undefined, '')).toEqual([]);
  });

  it('offers the ends after the start, within its period, and keeps an older time', () => {
    expect(endOptions(hours, '', '')).toEqual([]);
    expect(endOptions(hours, '10:30', '')).toEqual(['11:00', '11:30', '12:00']);
    expect(endOptions(hours, '17:00', '')).toEqual(['17:30', '18:00']);
    expect(endOptions(hours, '17:00', '19:00')).toEqual(['17:30', '18:00', '19:00']);
    // An appointment scheduled outside the working hours ends on its day.
    expect(endOptions(hours, '22:00', '')).toEqual(['22:30', '23:00', '23:30']);
  });

  it('finds the missing or wrong fields', () => {
    expect(validateAppointment(filled)).toEqual({});
    expect(
      validateAppointment({ ...filled, customerId: undefined, services: [], date: '', start: '', end: '' }),
    ).toEqual({
      customer: 'customerMissing',
      services: 'servicesMissing',
      date: 'dateMissing',
      start: 'startMissing',
      end: 'endMissing',
    });
    expect(validateAppointment({ ...filled, end: '13:00' })).toEqual({ end: 'endNotAfterStart' });
  });

  it('writes the details to send, without empty notes', () => {
    expect(appointmentDetails(filled)).toEqual({
      customerId: 'c1',
      startsAt: '2026-12-07T13:00:00.000Z',
      durationMinutes: 90,
      services: ['chimney-sweeping'],
      notes: 'Prévoir le hérisson.',
    });
    expect(appointmentDetails({ ...filled, notes: ' ' })).not.toHaveProperty('notes');
    expect(() => appointmentDetails({ ...filled, customerId: undefined })).toThrow();
  });

  it('tells whether the form was changed', () => {
    expect(isChanged(filled, { ...filled })).toBe(false);
    expect(isChanged({ ...filled, notes: '' }, filled)).toBe(true);
    expect(isChanged({ ...filled, services: ['roof-cleaning'] }, filled)).toBe(true);
  });
});
