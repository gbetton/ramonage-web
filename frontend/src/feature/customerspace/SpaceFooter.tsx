import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { PRIVACY_POLICY_PATH } from '../../common/privacyPolicyPath';
import styles from '../../ui/SiteFooter.module.css';

/** At the bottom of each page of the space, in the style of the public ones: how the data of the customer is used. */
export function SpaceFooter() {
  const { t } = useTranslation();
  return (
    <footer className={styles.light}>
      {/* In a new tab, so that what is typed in the space stays. */}
      <Link className={styles.link} to={PRIVACY_POLICY_PATH} target="_blank">
        {t('company.privacyPolicy')}
      </Link>
    </footer>
  );
}
