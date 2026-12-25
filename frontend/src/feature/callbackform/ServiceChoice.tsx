import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import fieldStyles from '../../ui/FormFields.module.css';
import { SERVICE_KINDS, type ServiceKind } from './callbackRequest';
import styles from './ServiceChoice.module.css';

interface ServiceChoiceProps {
  /** The id of the first checkbox, to put the focus on the group. */
  id: string;
  selected: readonly ServiceKind[];
  invalid: boolean;
  /** The id of [error], when it shows. */
  describedBy: string | undefined;
  /** The message under the choices, when none is made. */
  error: ReactNode;
  /** Called with the services chosen, always in the same order. */
  onChange: (services: ServiceKind[]) => void;
  /** What else is asked for chimney sweeping, in its row once it is chosen. */
  sweepingDetails: ReactNode;
}

/** What a visitor needs, one service or several: a checkbox for each, with what it covers. */
export function ServiceChoice({
  id,
  selected,
  invalid,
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
      <legend className={styles.legend}>{t('callback.servicesQuestion')}</legend>
      <span id={hintId} className={fieldStyles.hint}>
        {t('callback.servicesHint')}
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
                {t(`callback.service.${kind}.name`)}
              </span>
              <span id={`${id}-${kind}-text`} className={styles.text}>
                {t(`callback.service.${kind}.text`)}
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
