import { useTranslation } from 'react-i18next';
import styles from './Tags.module.css';

interface TagsProps {
  labels: string[];
  /** Ember for what matters most in a list, stone for the rest, dark on a dark band. */
  tone: 'ember' | 'stone' | 'dark';
}

/** Short values next to each other, or a dash when there is none, such as for a customer added before they existed. */
export function Tags({ labels, tone }: TagsProps) {
  const { t } = useTranslation();
  if (labels.length === 0) {
    return <span className={styles.none}>{t('customers.field.missing')}</span>;
  }
  return (
    <ul className={styles.tags}>
      {labels.map((label) => (
        <li key={label} className={styles[tone]}>
          {label}
        </li>
      ))}
    </ul>
  );
}
