import type { Customer } from './useCustomers';

/** "Camille Durand": the name as it is said. */
export function fullName(customer: Pick<Customer, 'firstName' | 'lastName'>): string {
  return [customer.firstName, customer.lastName].filter((part) => part !== undefined && part !== '').join(' ');
}

/** "Durand Camille": the name as the list is sorted. */
export function sortName(customer: Pick<Customer, 'firstName' | 'lastName'>): string {
  return [customer.lastName, customer.firstName].filter((part) => part !== undefined && part !== '').join(' ');
}

/** Lower case, without accents nor spaces: "Élise  Martin" and "elise martin" look the same. */
function simplify(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
    .replace(/\s+/g, '');
}

/** Whether the customer's name, phone, e-mail or address contains the text searched. */
export function matchesSearch(customer: Customer, search: string): boolean {
  const wanted = simplify(search);
  if (wanted === '') {
    return true;
  }
  return [fullName(customer), sortName(customer), customer.phone, customer.email ?? '', customer.address].some(
    (field) => simplify(field).includes(wanted),
  );
}
