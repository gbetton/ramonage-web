import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { LEGAL_NOTICE_PATH } from '../common/legalNoticePath';
import { PRIVACY_POLICY_PATH } from '../common/privacyPolicyPath';
import styles from './SiteFooter.module.css';

interface SiteFooterProps {
  /** Where the administrators sign in. */
  adminSignInPath: string;
  dark?: boolean;
}

/** At the bottom of what everybody sees: the legal notice and the privacy policy, then the discreet way to the sign-in of the administrators. */
export function SiteFooter({ adminSignInPath, dark = false }: SiteFooterProps) {
  const { t } = useTranslation();
  return (
    <footer className={dark ? styles.dark : styles.light}>
      <div className={styles.legal}>
        <Link className={styles.link} to={LEGAL_NOTICE_PATH}>
          {t('company.legalNotice')}
        </Link>
        <Link className={styles.link} to={PRIVACY_POLICY_PATH}>
          {t('company.privacyPolicy')}
        </Link>
      </div>
      <Link className={styles.adminLink} to={adminSignInPath}>
        {t('company.adminSignIn')}
      </Link>
    </footer>
  );
}
