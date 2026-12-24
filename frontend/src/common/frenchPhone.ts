const NATIONAL = /^0[1-9]( \d{2}){4}$/;
const INTERNATIONAL = /^\+33 [1-9]( \d{2}){4}$/;

/** The longest French number in its usual form: +33 6 12 34 56 78. */
export const MAX_FRENCH_PHONE_LENGTH = 17;

/**
 * Whether the phone is a French number in its usual form, and no other: 10 digits starting with 0, in pairs separated
 * by spaces (`06 12 34 56 78`), or +33 and the 9 digits after the 0 (`+33 6 12 34 56 78`). The same rule as the back
 * end.
 */
export function isValidFrenchPhone(phone: string): boolean {
  return NATIONAL.test(phone) || INTERNATIONAL.test(phone);
}

/** Splits digits in pairs separated by spaces: "012" → "01 2". */
function inPairs(digits: string): string {
  return digits.replace(/(\d{2})(?=\d)/g, '$1 ');
}

/**
 * The phone as it is typed, put in its usual form at every key: only digits (and a + at the start) are kept, and the
 * spaces are added. "0123456789" becomes "01 23 45 67 89", "+33123456789" becomes "+33 1 23 45 67 89"; anything
 * longer than a French number is cut.
 */
export function formatPhoneInput(typed: string): string {
  const digits = typed.replace(/\D/g, '');
  if (!typed.trimStart().startsWith('+')) {
    return inPairs(digits.slice(0, 10));
  }
  // +33, then the digit after the 0, then the other 8 digits in pairs.
  const international = digits.slice(0, 11);
  const country = international.slice(0, 2);
  const first = international.slice(2, 3);
  const rest = international.slice(3);
  return ['+' + country, first, inPairs(rest)].filter((part) => part !== '' && part !== '+').join(' ') || '+';
}

/** The characters that formatPhoneInput keeps from the text typed: the digits, and a + at the start. */
function keptBefore(typed: string, caret: number): number {
  const before = typed.slice(0, caret);
  return before.replace(/\D/g, '').length + (before.trimStart().startsWith('+') ? 1 : 0);
}

/**
 * Where the caret goes once the text typed is formatted: after the same digits as before, so that a digit corrected in
 * the middle of the number does not send the caret to the end. "06 12 4| 56 78" (the 3 just removed) gives the
 * position after "06 12" in "06 12 45 67 8".
 */
export function caretAfterFormat(typed: string, caret: number, formatted: string): number {
  const kept = keptBefore(typed, caret);
  if (kept === 0) {
    return 0;
  }
  let seen = 0;
  for (let index = 0; index < formatted.length; index++) {
    if (formatted[index] !== ' ') {
      seen++;
      if (seen === kept) {
        return index + 1;
      }
    }
  }
  return formatted.length;
}
