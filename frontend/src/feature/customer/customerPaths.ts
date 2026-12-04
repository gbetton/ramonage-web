export const CUSTOMERS_PATH = '/clients';

/** The page of a customer: the list, with that customer's details next to it. */
export function customerPath(id: string): string {
  return `${CUSTOMERS_PATH}/${id}`;
}
