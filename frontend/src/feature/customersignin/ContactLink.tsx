import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import { MailIcon } from '../../ui/MailIcon';
import styles from './CustomerSignIn.module.css';

/** Starts an email to the company, once an administrator has set its address. */
export function ContactLink({ email }: { email: string | undefined }) {
  const { t } = useTranslation();
  return (
    email !== undefined && (
      <a className={`${buttons.secondary} ${styles.action}`} href={`mailto:${email}`}>
        <span className={styles.icon}>
          <MailIcon />
        </span>
        {t('customerSignIn.write', { email })}
      </a>
    )
  );
}
