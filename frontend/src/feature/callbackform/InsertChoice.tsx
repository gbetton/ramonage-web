import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { INSERT_TYPES, type InsertType } from '../../common/insertTypes';
import fieldStyles from '../../ui/FormFields.module.css';
import styles from '../../ui/ServiceChoice.module.css';

interface InsertChoiceProps {
  selected: readonly InsertType[];
  /** Called with the insert types chosen, always in the same order. */
  onChange: (inserts: InsertType[]) => void;
}

/** The insert types of a visitor who needs chimney sweeping: a checkbox for each, none required. */
export function InsertChoice({ selected, onChange }: InsertChoiceProps) {
  const { t } = useTranslation();
  const hintId = useId();
  return (
    <fieldset className={styles.inserts} aria-describedby={hintId}>
      <legend className={styles.legend}>{t('callback.insertsQuestion')}</legend>
      <span id={hintId} className={fieldStyles.hint}>
        {t('callback.insertsHint')}
      </span>
      <div>
        {INSERT_TYPES.map((type) => (
          <label key={type} className={styles.insert}>
            <input
              type="checkbox"
              className={styles.checkbox}
              checked={selected.includes(type)}
              onChange={(event) => {
                const checked = event.target.checked;
                onChange(INSERT_TYPES.filter((other) => (other === type ? checked : selected.includes(other))));
              }}
            />
            {t(`customers.appliance.insert.${type}`)}
          </label>
        ))}
      </div>
    </fieldset>
  );
}
