import type { Customer } from './useCustomers';

/** "Camille Durand": the name as it is said. */
export function fullName(customer: Pick<Customer, 'firstName' | 'lastName'>): string {
  return [customer.firstName, customer.lastName].filter((part) => part !== undefined && part !== '').join(' ');
}

/** "Durand Camille": the name as the list is sorted. */
export function sortName(customer: Pick<Customer, 'firstName' | 'lastName'>): string {
  return [customer.lastName, customer.firstName].filter((part) => part !== undefined && part !== '').join(' ');
}
