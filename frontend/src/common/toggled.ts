/** The choices with [value] selected, or no longer selected if it was, in the order of [all]. */
export function toggled<T>(all: readonly T[], selected: readonly T[], value: T): T[] {
  return all.filter((choice) => (choice === value ? !selected.includes(choice) : selected.includes(choice)));
}
