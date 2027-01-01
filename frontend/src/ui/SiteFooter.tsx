import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { LEGAL_NOTICE_PATH } from '../common/legalNoticePath';
import { PRIVACY_POLICY_PATH } from '../common/privacyPolicyPath';
import styles from './SiteFooter.module.css';

interface SiteFooterProps {
  /** Where the administrators sign in. */
  adminSignInPath: string;
  dark?: boolean;
  /**
   * In the white panel: shorter links, which stay on one line there. The legal texts open in a new tab, so that what is
   * typed in the form above stays.
   */
  inPanel?: boolean;
  /** Leaves the privacy policy out, when what is above already links to it. */
  policyLinked?: boolean;
}

/** At the bottom of what everybody sees: the legal notice and the privacy policy, then the discreet way to the sign-in of the administrators. */
export function SiteFooter({ adminSignInPath, dark = false, inPanel = false, policyLinked = false }: SiteFooterProps) {
  const { t } = useTranslation();
  const target = inPanel ? '_blank' : undefined;
  return (
    <footer className={inPanel ? styles.panel : dark ? styles.dark : styles.light}>
      <div className={styles.legal}>
        <Link className={styles.link} to={LEGAL_NOTICE_PATH} target={target}>
          {t('company.legalNotice')}
        </Link>
        {!policyLinked && (
          <Link className={styles.link} to={PRIVACY_POLICY_PATH} target={target}>
            {t(inPanel ? 'company.privacyPolicyShort' : 'company.privacyPolicy')}
          </Link>
        )}
      </div>
      <Link className={styles.adminLink} to={adminSignInPath}>
        {t(inPanel ? 'company.adminSignInShort' : 'company.adminSignIn')}
      </Link>
    </footer>
  );
}
