import type { components } from '../../api/schema';
import { isValidFrenchPhone } from '../../common/frenchPhone';
import type { InsertType } from '../../common/insertTypes';

/** What a visitor gives; `subject`, hidden from them, is a trap for the robots. */
export type CallbackRequest = Omit<components['schemas']['CallbackRequest'], 'subject' | 'inserts'> & {
  /** In the order of `INSERT_TYPES`; empty without an answer. */
  inserts: InsertType[];
};

export type ServiceKind = components['schemas']['ServiceKind'];

/** The services of the company, in the order they are offered. */
export const SERVICE_KINDS: readonly ServiceKind[] = ['chimney-sweeping', 'roof-cleaning'];

export type CallbackField = keyof CallbackRequest;

/** The fields in the order of the form. */
export const FIELD_ORDER: readonly CallbackField[] = ['services', 'inserts', 'lastName', 'firstName', 'phone', 'town'];

export const MAX_NAME_LENGTH = 100;
export const MAX_TOWN_LENGTH = 100;

export const EMPTY_REQUEST: CallbackRequest = {
  services: [],
  inserts: [],
  lastName: '',
  firstName: '',
  phone: '',
  town: '',
};

/** Why a field is not valid: the key of its message in `callback.error`. */
export type CallbackError =
  'servicesMissing' | 'lastNameMissing' | 'firstNameMissing' | 'phoneMissing' | 'phoneInvalid' | 'townMissing';

/** What is sent: the values typed, without the spaces around, and the insert types only for chimney sweeping. */
export function trimmed(values: CallbackRequest): CallbackRequest {
  return {
    services: values.services,
    inserts: values.services.includes('chimney-sweeping') ? values.inserts : [],
    lastName: values.lastName.trim(),
    firstName: values.firstName.trim(),
    phone: values.phone.trim(),
    town: values.town.trim(),
  };
}

/** The fields that are missing or not valid; the lengths are already limited by the fields. */
export function validateCallback(values: CallbackRequest): Partial<Record<CallbackField, CallbackError>> {
  const { services, lastName, firstName, phone, town } = trimmed(values);
  const errors: Partial<Record<CallbackField, CallbackError>> = {};
  if (services.length === 0) {
    errors.services = 'servicesMissing';
  }
  if (lastName === '') {
    errors.lastName = 'lastNameMissing';
  }
  if (firstName === '') {
    errors.firstName = 'firstNameMissing';
  }
  if (phone === '') {
    errors.phone = 'phoneMissing';
  } else if (!isValidFrenchPhone(phone)) {
    errors.phone = 'phoneInvalid';
  }
  if (town === '') {
    errors.town = 'townMissing';
  }
  return errors;
}
