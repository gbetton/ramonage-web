import { METERS_PER_KILOMETER, SECONDS_PER_MINUTE, useDistances, type Road } from '../location/useDistances';
import { usePlanningSettings, type Travel } from '../planning/usePlanningSettings';
import type { IsNear } from './proximity';

/** Whether a road is within the maximum, in kilometers or minutes as the road shown in the planning settings. */
export function isWithin(road: Road, travel: Travel, maximum: number): boolean {
  return travel === 'distance'
    ? road.meters <= maximum * METERS_PER_KILOMETER
    : road.seconds <= maximum * SECONDS_PER_MINUTE;
}

/**
 * Whether the appointments of each of the others are near the customer chosen: their own, or within the maximum, in
 * kilometers or minutes as the road shown in the planning settings; a road not known is not near. Undefined without a
 * customer, and while the roads or the settings are loading: the availability is then shown without proximity.
 * Unless the [exact] roads are shown too, the others beyond the maximum as the crow flies are not measured.
 */
export function useNearness(
  customerId: string | undefined,
  others: readonly string[],
  maximum: number,
  exact = false,
): IsNear | undefined {
  const settings = usePlanningSettings().data;
  // The roads are asked once the settings say whether the maximum is in kilometers or minutes.
  const within = settings === undefined ? undefined : { travel: settings.travel, maximum };
  const distances = useDistances(
    exact || settings !== undefined ? customerId : undefined,
    others,
    exact ? undefined : within,
  );
  if (customerId === undefined || settings === undefined || distances.isLoading) {
    return undefined;
  }
  const roads = distances.data;
  return (other) => {
    if (other === customerId) {
      return true;
    }
    const road = roads?.get(other);
    if (road === undefined) {
      return false;
    }
    return isWithin(road, settings.travel, maximum);
  };
}
