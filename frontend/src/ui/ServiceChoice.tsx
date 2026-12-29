import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { SERVICE_KINDS, type ServiceKind } from '../common/services';
import fieldStyles from './FormFields.module.css';
import styles from './ServiceChoice.module.css';

interface ServiceChoiceProps {
  legend: string;
  hint: string;
  /** The id of the first checkbox, to put the focus on the group. */
  id: string;
  selected: readonly ServiceKind[];
  invalid?: boolean;
  /** The id of [error], when it shows. */
  describedBy?: string | undefined;
  /** The message under the choices, when none is made. */
  error?: ReactNode;
  /** Called with the services chosen, always in the same order. */
  onChange: (services: ServiceKind[]) => void;
  /** What else is asked for chimney sweeping, in its row once it is chosen. */
  sweepingDetails?: ReactNode;
}

/** What a visitor or a customer needs, one service or several: a checkbox for each, with what it covers. */
export function ServiceChoice({
  legend,
  hint,
  id,
  selected,
  invalid = false,
  describedBy,
  error,
  onChange,
  sweepingDetails,
}: ServiceChoiceProps) {
  const { t } = useTranslation();
  const hintId = `${id}-hint`;
  return (
    <fieldset
      className={styles.group}
      aria-describedby={[hintId, describedBy].filter((part) => part !== undefined).join(' ')}
    >
      <legend className={styles.legend}>{legend}</legend>
      <span id={hintId} className={fieldStyles.hint}>
        {hint}
      </span>
      {SERVICE_KINDS.map((kind, index) => (
        <div key={kind} className={styles.service}>
          <label className={styles.row}>
            <input
              id={index === 0 ? id : undefined}
              type="checkbox"
              className={styles.checkbox}
              aria-labelledby={`${id}-${kind}`}
              aria-describedby={`${id}-${kind}-text`}
              aria-invalid={invalid}
              checked={selected.includes(kind)}
              onChange={(event) => {
                const checked = event.target.checked;
                onChange(SERVICE_KINDS.filter((other) => (other === kind ? checked : selected.includes(other))));
              }}
            />
            <span>
              <span id={`${id}-${kind}`} className={styles.name}>
                {t(`services.${kind}.name`)}
              </span>
              <span id={`${id}-${kind}-text`} className={styles.text}>
                {t(`services.${kind}.text`)}
              </span>
            </span>
          </label>
          {kind === 'chimney-sweeping' && selected.includes(kind) && sweepingDetails}
        </div>
      ))}
      {error}
    </fieldset>
  );
}
