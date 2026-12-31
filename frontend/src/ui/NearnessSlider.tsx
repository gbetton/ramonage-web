import { useTranslation } from 'react-i18next';
import styles from './NearnessSlider.module.css';

const NEARNESS = { min: 10, max: 60, step: 10 };
const STEPS = Array.from(
  { length: (NEARNESS.max - NEARNESS.min) / NEARNESS.step + 1 },
  (_, index) => NEARNESS.min + index * NEARNESS.step,
);

interface NearnessSliderProps {
  id: string;
  /** Whether the value is a distance, in kilometers, or a driving time, in minutes. */
  travel: 'distance' | 'time';
  value: number;
  onChange: (value: number) => void;
}

/**
 * A slider from 10 to 60 by tens, with a tick under each step and the values at both ends: up to how many kilometers
 * or minutes another appointment is near.
 */
export function NearnessSlider({ id, travel, value, onChange }: NearnessSliderProps) {
  const { t } = useTranslation();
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
