import { describe, expect, it } from 'vitest';
import {
  appointmentDetails,
  durationMinutes,
  emptyForm,
  formValues,
  isChanged,
  endAfter,
  endOptions,
  proposedEnd,
  SLOTS,
  startOptions,
  validateAppointment,
  type AppointmentFormValues,
} from './appointmentForm';
import type { Appointment } from './useAppointments';

const filled: AppointmentFormValues = {
  customerId: 'c1',
  customerSearch: 'Durand Camille',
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
      customer: { id: 'c1', lastName: 'Durand', phone: '06 12 34 56 78', address: '12 Rue des Lilas 74000 Annecy' },
      startsAt: '2026-12-07T13:00:00Z',
      durationMinutes: 90,
    };
    expect(formValues(appointment, 'Durand')).toEqual({ ...filled, customerSearch: 'Durand', notes: '' });
  });

  it('gives the duration, or null without a positive one', () => {
    expect(durationMinutes(filled)).toBe(90);
    expect(durationMinutes({ ...filled, end: '14:00' })).toBeNull();
    expect(durationMinutes({ ...filled, start: '' })).toBeNull();
  });

  it('proposes an end an hour after the start, the same day', () => {
    expect(proposedEnd('09:30')).toBe('10:30');
    expect(proposedEnd('18:30')).toBe('19:00');
    expect(proposedEnd('19:00')).toBe('');
    expect(proposedEnd('')).toBe('');
    expect(endAfter('09:00', '11:00', true)).toBe('11:00');
    expect(endAfter('11:00', '11:00', true)).toBe('12:00');
    expect(endAfter('09:00', '11:00', false)).toBe('10:00');
  });

  it('offers the slots of 30 minutes from 8 h to 19 h, and keeps an older time', () => {
    expect(SLOTS[0]).toBe('08:00');
    expect(SLOTS[1]).toBe('08:30');
    expect(SLOTS.at(-1)).toBe('19:00');
    expect(startOptions('')).toEqual(SLOTS.slice(0, -1));
    expect(startOptions('07:15')[0]).toBe('07:15');
    expect(endOptions('', '')).toEqual([]);
    expect(endOptions('18:00', '')).toEqual(['18:30', '19:00']);
    expect(endOptions('18:00', '20:00')).toEqual(['18:30', '19:00', '20:00']);
  });

  it('finds the missing or wrong fields', () => {
    expect(validateAppointment(filled)).toEqual({});
    expect(validateAppointment({ ...filled, customerId: undefined, date: '', start: '', end: '' })).toEqual({
      customer: 'customerMissing',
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
      notes: 'Prévoir le hérisson.',
    });
    expect(appointmentDetails({ ...filled, notes: ' ' })).not.toHaveProperty('notes');
    expect(() => appointmentDetails({ ...filled, customerId: undefined })).toThrow();
  });

  it('tells whether the form was changed', () => {
    expect(isChanged(filled, { ...filled })).toBe(false);
    expect(isChanged({ ...filled, notes: '' }, filled)).toBe(true);
  });
});
