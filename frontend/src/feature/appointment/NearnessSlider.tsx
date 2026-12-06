import { useTranslation } from 'react-i18next';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import styles from './NearnessSlider.module.css';

/** Up to which distance or driving time another appointment is near, when the form opens. */
export const DEFAULT_NEARNESS = 10;
const NEARNESS = { min: 10, max: 60, step: 10 };
const STEPS = Array.from(
  { length: (NEARNESS.max - NEARNESS.min) / NEARNESS.step + 1 },
  (_, index) => NEARNESS.min + index * NEARNESS.step,
);

interface NearnessSliderProps {
  id: string;
  value: number;
  onChange: (value: number) => void;
}

/**
 * A slider from 10 to 60 by tens, with a tick under each step and the values at both ends: up to how many kilometers
 * or minutes, as the road shown in the planning settings of the administrator, another appointment is near.
 */
export function NearnessSlider({ id, value, onChange }: NearnessSliderProps) {
  const { t } = useTranslation();
  // The distance until the settings are known, as on a new account.
  const travel = usePlanningSettings().data?.travel ?? 'distance';
  const text = t(`appointments.nearness.${travel}`, { count: value });

  return (
    <div className={styles.nearness}>
      <label htmlFor={id} className={styles.label}>
        {t('appointments.nearness.label')}
      </label>
      <div className={styles.track}>
        <input
          id={id}
          type="range"
          className={styles.slider}
          {...NEARNESS}
          value={value}
          aria-valuetext={text}
          onChange={(event) => {
            onChange(Number(event.target.value));
          }}
        />
        {/* The steps, for the eye only: the slider reads out its own value. */}
        <div className={styles.ticks} aria-hidden="true">
          {STEPS.map((step) => (
            <span key={step} className={styles.tick}>
              <span className={styles.tickValue}>{step === NEARNESS.min || step === NEARNESS.max ? step : ''}</span>
            </span>
          ))}
        </div>
      </div>
      {/* Already read out by the slider, from its aria-valuetext. */}
      <span className={styles.value} aria-hidden="true">
        {text}
      </span>
    </div>
  );
}
