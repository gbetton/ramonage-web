import { describe, expect, it } from 'vitest';
import { customerDetails, EMPTY_FORM, formValues, validateCustomer } from './customerForm';

const filled = {
  firstName: ' Camille ',
  lastName: ' Durand ',
  phone: ' 06 12 34 56 78 ',
  email: ' camille.durand@example.com ',
  address: ' 12 Rue des Lilas 74000 Annecy ',
  notes: ' Chien dans le jardin. ',
};

describe('customerForm', () => {
  it('requires the last name, the phone and the address', () => {
    expect(validateCustomer(EMPTY_FORM)).toEqual({
      lastName: 'lastNameMissing',
      phone: 'phoneMissing',
      address: 'addressMissing',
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
    });
    expect(customerDetails({ ...filled, firstName: ' ', email: '', notes: '' })).toEqual({
      lastName: 'Durand',
      phone: '06 12 34 56 78',
      address: '12 Rue des Lilas 74000 Annecy',
    });
  });

  it('fills the form with a customer', () => {
    expect(
      formValues({
        id: '1',
        lastName: 'Durand',
        phone: '06 12 34 56 78',
        address: 'Annecy',
        createdAt: '2026-12-01T09:00:00Z',
        updatedAt: '2026-12-01T09:00:00Z',
      }),
    ).toEqual({ ...EMPTY_FORM, lastName: 'Durand', phone: '06 12 34 56 78', address: 'Annecy' });
  });
});
