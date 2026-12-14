import { useDistances, type Road } from '../location/useDistances';
import { usePlanningSettings, type Travel } from '../planning/usePlanningSettings';
import type { IsNear } from './proximity';

const METERS_PER_KILOMETER = 1000;
const SECONDS_PER_MINUTE = 60;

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
 */
export function useNearness(
  customerId: string | undefined,
  others: readonly string[],
  maximum: number,
): IsNear | undefined {
  const distances = useDistances(customerId, others);
  const settings = usePlanningSettings().data;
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
