/** The address of a link that calls a phone number: "06 39 98 12 34" → "tel:0639981234". */
export function telAddress(phone: string): string {
  return `tel:${phone.replaceAll(' ', '')}`;
}
