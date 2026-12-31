import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import back from '../../ui/BackLink.module.css';
import { CUSTOMER_SPACE_PATH } from './customerSpacePaths';
import styles from './SpaceTitle.module.css';

/** The title of a page opened from the home of the space, under the link back to it. */
export function SpaceTitle({ children }: { children: string }) {
  const { t } = useTranslation();
  return (
    <div>
      <Link to={CUSTOMER_SPACE_PATH} className={back.back}>
        {t('customerSpace.back')}
      </Link>
      <h1 className={styles.title}>{children}</h1>
    </div>
  );
}
