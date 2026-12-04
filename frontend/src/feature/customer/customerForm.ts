import { isValidEmail } from '../../common/email';
import { isValidFrenchPhone } from '../../common/frenchPhone';
import type { Customer, CustomerDetails } from './useCustomers';

/** The fields of the form, as typed. */
export interface CustomerFormValues {
  firstName: string;
  lastName: string;
  phone: string;
  email: string;
  address: string;
  notes: string;
}

export const MAX_LENGTH = { firstName: 100, lastName: 100, phone: 30, email: 254, address: 300, notes: 2000 } as const;

/** Why a field is not valid: the key of its message in `customers.form.error`. */
export type FieldError = 'lastNameMissing' | 'phoneMissing' | 'phoneInvalid' | 'emailInvalid' | 'addressMissing';

export type CustomerFormErrors = Partial<Record<keyof CustomerFormValues, FieldError>>;

export const EMPTY_FORM: CustomerFormValues = {
  firstName: '',
  lastName: '',
  phone: '',
  email: '',
  address: '',
  notes: '',
};

/** The form filled with a customer's details, to change them. */
export function formValues(customer: Customer): CustomerFormValues {
  return {
    firstName: customer.firstName ?? '',
    lastName: customer.lastName,
    phone: customer.phone,
    email: customer.email ?? '',
    address: customer.address,
    notes: customer.notes ?? '',
  };
}

/** The fields that are missing or not valid; the lengths are already limited by the fields. */
export function validateCustomer(values: CustomerFormValues): CustomerFormErrors {
  const errors: CustomerFormErrors = {};
  if (values.lastName.trim() === '') {
    errors.lastName = 'lastNameMissing';
  }
  if (values.phone.trim() === '') {
    errors.phone = 'phoneMissing';
  } else if (!isValidFrenchPhone(values.phone.trim())) {
    errors.phone = 'phoneInvalid';
  }
  const email = values.email.trim();
  // Written in lower case: the address is not rewritten.
  if (email !== '' && (email !== email.toLowerCase() || !isValidEmail(email))) {
    errors.email = 'emailInvalid';
  }
  if (values.address.trim() === '') {
    errors.address = 'addressMissing';
  }
  return errors;
}

/** The details to send, from a valid form: trimmed, without the empty optional fields. */
export function customerDetails(values: CustomerFormValues): CustomerDetails {
  const optional = (value: string) => (value.trim() === '' ? undefined : value.trim());
  const firstName = optional(values.firstName);
  const email = optional(values.email);
  const notes = optional(values.notes);
  return {
    lastName: values.lastName.trim(),
    phone: values.phone.trim(),
    address: values.address.trim(),
    ...(firstName === undefined ? {} : { firstName }),
    ...(email === undefined ? {} : { email }),
    ...(notes === undefined ? {} : { notes }),
  };
}
