import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import textField from '../../ui/TextField.module.css';
import { slotText } from '../appointment/appointmentText';
import styles from './WorkingHoursForm.module.css';
import { WORK_TIMES, workingHoursError } from './workingHours';
import { InvalidWorkingHoursError, useChangeWorkingHours, useWorkingHours, type WorkingHours } from './useWorkingHours';

/** The morning and the afternoon in which the appointments are scheduled, set by the administrators. */
export function WorkingHoursForm() {
  const { t } = useTranslation();
  const workingHours = useWorkingHours();

  return (
    <section className={formCard.card} aria-labelledby="working-hours-title">
      <h2 id="working-hours-title" className={formCard.title}>
        {t('workingHours.title')}
      </h2>
      <p className={formCard.help}>{t('workingHours.help')}</p>
      {workingHours.isError && (
        <p role="alert" className={formCard.error}>
          {t('workingHours.loadError')}
        </p>
      )}
      {workingHours.data !== undefined && <HoursFields saved={workingHours.data} />}
    </section>
  );
}

type Period = keyof WorkingHours;
type Bound = 'start' | 'end';

const PERIODS: Period[] = ['morning', 'afternoon'];

function sameHours(a: WorkingHours, b: WorkingHours): boolean {
  return PERIODS.every((period) => a[period].start === b[period].start && a[period].end === b[period].end);
}

function HoursFields({ saved }: { saved: WorkingHours }) {
  const { t } = useTranslation();
  const changeWorkingHours = useChangeWorkingHours();
  const [values, setValues] = useState(saved);
  // The hours the fields started from: when they are loaded again, changed by another administrator, the fields
  // follow, unless they were changed here.
  const [shown, setShown] = useState(saved);
  if (saved !== shown) {
    setShown(saved);
    if (sameHours(values, shown)) {
      setValues(saved);
    }
  }
  const [done, setDone] = useState(false);
  const invalid = workingHoursError(values);
  const changed = !sameHours(values, saved);

  function change(period: Period, bound: Bound, time: string) {
    setValues({ ...values, [period]: { ...values[period], [bound]: time } });
    setDone(false);
    changeWorkingHours.reset();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    changeWorkingHours.mutate(values, {
      onSuccess: () => {
        setDone(true);
      },
    });
  }

  function timeSelect(period: Period, bound: Bound) {
    return (
      <select
        className={`${textField.input} ${textField.select}`}
        aria-label={t(`workingHours.${period}.${bound}`)}
        aria-invalid={invalid !== null}
        value={values[period][bound]}
        onChange={(event) => {
          change(period, bound, event.target.value);
        }}
      >
        {WORK_TIMES.map((time) => (
          <option key={time} value={time}>
            {slotText(t, time)}
          </option>
        ))}
      </select>
    );
  }

  return (
    <form className={styles.form} noValidate onSubmit={submit}>
      <div className={styles.periods}>
        {PERIODS.map((period) => (
          <div key={period} role="group" aria-labelledby={`working-hours-${period}`} className={styles.period}>
            <span id={`working-hours-${period}`} className={styles.periodName}>
              {t(`workingHours.${period}.name`)}
            </span>
            {timeSelect(period, 'start')}
            <span className={styles.to}>{t('workingHours.to')}</span>
            {timeSelect(period, 'end')}
          </div>
        ))}
      </div>
      {invalid !== null && (
        <p role="alert" className={formCard.error}>
          {t(`workingHours.error.${invalid}`)}
        </p>
      )}
      {changeWorkingHours.isError && (
        <p role="alert" className={formCard.error}>
          {t(
            changeWorkingHours.error instanceof InvalidWorkingHoursError
              ? 'workingHours.error.refused'
              : 'workingHours.error.failed',
          )}
        </p>
      )}
      {done && (
        <p role="status" className={formCard.success}>
          {t('workingHours.saved')}
        </p>
      )}
      {/* Greyed out until the hours are changed and valid: invalid hours are never sent. */}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={!changed || invalid !== null || changeWorkingHours.isPending}
      >
        {t('workingHours.submit')}
      </button>
    </form>
  );
}
