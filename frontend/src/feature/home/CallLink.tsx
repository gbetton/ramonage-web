import { useTranslation } from 'react-i18next';
import styles from './CallLink.module.css';
import { PhoneIcon } from './PhoneIcon';
import { telAddress } from './telAddress';

/** Starts a call to the company, on a device that can. */
export function CallLink({ phone }: { phone: string }) {
  const { t } = useTranslation();
  return (
    <a className={styles.call} href={telAddress(phone)}>
      <span className={styles.icon}>
        <PhoneIcon />
      </span>
      {t('home.call', { phone })}
    </a>
  );
}
