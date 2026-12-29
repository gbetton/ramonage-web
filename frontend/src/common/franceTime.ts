// The appointments take place in France: their days and times follow the clock there, whatever the time zone of the
// browser. A Date whose day and time, read in the browser's zone, are those of the clock in France is called a clock.

const clockParts = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Europe/Paris',
  hourCycle: 'h23',
  year: 'numeric',
  month: 'numeric',
  day: 'numeric',
  hour: 'numeric',
  minute: 'numeric',
  second: 'numeric',
});

type ClockFields = [year: number, month: number, day: number, hours: number, minutes: number, seconds: number];

/** What the clock in France shows at the moment, the month from 0 as in a Date. */
function clockFields(moment: Date): ClockFields {
  const parts = new Map(clockParts.formatToParts(moment).map(({ type, value }) => [type, Number(value)]));
  const field = (type: Intl.DateTimeFormatPartTypes) => parts.get(type) ?? 0;
  return [field('year'), field('month') - 1, field('day'), field('hour'), field('minute'), field('second')];
}

/** The clock in France at a moment, such as the start of an appointment as the API gives it. */
export function inFrance(moment: string | Date): Date {
  return new Date(...clockFields(new Date(moment)));
}

/** The clock in France now. */
export function nowInFrance(): Date {
  return inFrance(new Date());
}

/** The moment when the clock in France shows the day and time of [clock]. */
export function fromFrance(clock: Date): Date {
  const shown = Date.UTC(
    clock.getFullYear(),
    clock.getMonth(),
    clock.getDate(),
    clock.getHours(),
    clock.getMinutes(),
    clock.getSeconds(),
  );
  // The offset at about that moment, then at the moment it gives: they differ only around a change of the clocks.
  const offsetAt = (time: number) => Date.UTC(...clockFields(new Date(time))) - time;
  return new Date(shown - offsetAt(shown - offsetAt(shown)));
}
