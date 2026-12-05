import { describe, expect, it } from 'vitest';
import {
  customerDetails,
  EMPTY_FORM,
  formValues,
  HEATING_SYSTEMS,
  INSERT_TYPES,
  isChanged,
  toggled,
  validateCustomer,
  type CustomerFormValues,
} from './customerForm';

const filled: CustomerFormValues = {
  firstName: ' Camille ',
  lastName: ' Durand ',
  phone: ' 06 12 34 56 78 ',
  email: ' camille.durand@example.com ',
  address: ' 12 Rue des Lilas 74000 Annecy ',
  notes: ' Chien dans le jardin. ',
  inserts: ['wood'],
  fluePipe: true,
  heatingSystems: ['wood-stove', 'insert'],
};

describe('customerForm', () => {
  it('requires the last name, the phone, the address, an insert type and a heating system', () => {
    expect(validateCustomer(EMPTY_FORM)).toEqual({
      lastName: 'lastNameMissing',
      phone: 'phoneMissing',
      address: 'addressMissing',
      inserts: 'insertsMissing',
      heatingSystems: 'heatingSystemsMissing',
    });
    expect(validateCustomer(filled)).toEqual({});
  });

  it('checks the phone and the e-mail', () => {
    expect(validateCustomer({ ...filled, phone: '06 12 34 56', email: 'camille' })).toEqual({
      phone: 'phoneInvalid',
      email: 'emailInvalid',
    });
    expect(validateCustomer({ ...filled, phone: '0612345678', email: 'Camille.Durand@example.com' })).toEqual({
      phone: 'phoneInvalid',
      email: 'emailInvalid',
    });
    expect(validateCustomer({ ...filled, phone: '+33 6 12 34 56 78' })).toEqual({});
  });

  it('sends the details trimmed, without the empty optional fields', () => {
    expect(customerDetails(filled)).toEqual({
      firstName: 'Camille',
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      email: 'camille.durand@example.com',
      address: '12 Rue des Lilas 74000 Annecy',
      notes: 'Chien dans le jardin.',
      inserts: ['wood'],
      fluePipe: true,
      heatingSystems: ['wood-stove', 'insert'],
    });
    expect(customerDetails({ ...filled, firstName: ' ', email: '', notes: '', fluePipe: false })).toEqual({
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: '12 Rue des Lilas 74000 Annecy',
      inserts: ['wood'],
      fluePipe: false,
      heatingSystems: ['wood-stove', 'insert'],
    });
  });

  it('fills the form with a customer, the appliances in the order of the choices', () => {
    const customer = {
      id: '1',
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: 'Annecy',
      inserts: ['oil', 'wood'] as const,
      fluePipe: true,
      heatingSystems: ['cesa', 'insert'] as const,
      createdAt: '2026-12-01T09:00:00Z',
      updatedAt: '2026-12-01T09:00:00Z',
    };
    expect(
      formValues({ ...customer, inserts: [...customer.inserts], heatingSystems: [...customer.heatingSystems] }),
    ).toEqual({
      ...EMPTY_FORM,
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: 'Annecy',
      inserts: ['wood', 'oil'],
      fluePipe: true,
      heatingSystems: ['insert', 'cesa'],
    });
    expect(formValues({ ...customer, inserts: [], heatingSystems: [], fluePipe: false })).toMatchObject({
      inserts: [],
      fluePipe: false,
      heatingSystems: [],
    });
  });

  it('selects a choice, or no longer, keeping the order of the choices', () => {
    expect(toggled(INSERT_TYPES, ['oil'], 'wood')).toEqual(['wood', 'oil']);
    expect(toggled(INSERT_TYPES, ['wood', 'oil'], 'wood')).toEqual(['oil']);
    expect(toggled(HEATING_SYSTEMS, [], 'cesa')).toEqual(['cesa']);
  });

  it('tells whether the form changed', () => {
    expect(isChanged(filled, filled)).toBe(false);
    expect(isChanged({ ...filled, heatingSystems: ['insert'] }, filled)).toBe(true);
    expect(isChanged({ ...filled, fluePipe: false }, filled)).toBe(true);
    expect(isChanged({ ...filled, notes: 'Chien.' }, filled)).toBe(true);
  });
});
