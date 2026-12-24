import { useTranslation } from 'react-i18next';
import { telAddress } from '../../common/telAddress';
import buttons from '../../ui/Button.module.css';
import { PhoneIcon } from '../../ui/PhoneIcon';
import styles from './TooManyRequests.module.css';

/** Says that the request was refused as one too many, and offers to call the company when its number is known. */
export function TooManyRequests({ companyPhone }: { companyPhone: string | undefined }) {
  const { t } = useTranslation();
  return (
    <div role="alert" className={styles.notice}>
      <div className={styles.message}>
        <strong className={styles.title}>{t('callback.tooMany.title')}</strong>
        <p className={styles.text}>
          {t(companyPhone === undefined ? 'callback.tooMany.text' : 'callback.tooMany.textWithPhone')}
        </p>
      </div>
      {companyPhone !== undefined && (
        <a className={`${buttons.dark} ${styles.call}`} href={telAddress(companyPhone)}>
          <span className={styles.icon}>
            <PhoneIcon />
          </span>
          {t('callback.tooMany.call', { phone: companyPhone })}
        </a>
      )}
    </div>
  );
}
