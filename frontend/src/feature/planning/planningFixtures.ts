import type { CustomerNearness } from './useCustomerNearness';
import type { PlanningSettings } from './usePlanningSettings';

/** The planning settings of an administrator who never changed them: the road shown as a distance. */
export const defaultPlanningSettings: PlanningSettings = { travel: 'distance' };

/** How near another appointment a slot is offered to a customer, until an administrator changes it. */
export const defaultCustomerNearness: CustomerNearness = { travel: 'distance', maximum: 10 };
