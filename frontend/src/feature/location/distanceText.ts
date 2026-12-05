import type { TFunction } from 'i18next';

const oneDecimal = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });

/** "800 m" under a kilometer, by hundreds of meters; "9,4 km" under 10 km; "12 km" beyond. */
export function distanceText(t: TFunction, meters: number): string {
  if (meters < 950) {
    return t('location.meters', { meters: Math.max(100, Math.round(meters / 100) * 100) });
  }
  const kilometers = meters / 1000;
  return t('location.kilometers', {
    kilometers: kilometers < 10 ? oneDecimal.format(kilometers) : String(Math.round(kilometers)),
  });
}
