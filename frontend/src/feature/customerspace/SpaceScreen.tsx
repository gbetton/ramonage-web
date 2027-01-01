import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate } from 'react-router';
import { HOME_PATH } from '../../common/homePath';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { SignOutIcon } from '../../ui/SignOutIcon';
import { OpeningScreen } from '../auth/OpeningScreen';
import { useSession } from '../auth/useSession';
import { useSignOut } from '../auth/useSignOut';
import { CUSTOMER_SIGN_IN_PATH } from '../customersignin/customerSignInPaths';
import styles from './SpaceScreen.module.css';
import { SpaceFooter } from './SpaceFooter';
import { useSpaceCustomer, type SpaceCustomer } from './useSpaceCustomer';

interface SpaceScreenProps {
  /** On the dark band under the bar, if any. */
  band?: (customer: SpaceCustomer) => ReactNode;
  children: (customer: SpaceCustomer) => ReactNode;
}

/** A page of the signed-in customer, under the bar of their space; anybody else goes to the customers' sign-in. */
export function SpaceScreen(props: SpaceScreenProps) {
  const { data: session } = useSession();
  return session?.signedInAs === 'customer' ? <Screen {...props} /> : <Navigate to={CUSTOMER_SIGN_IN_PATH} replace />;
}

function Screen({ band, children }: SpaceScreenProps) {
  const { t } = useTranslation();
  const { data: customer, isError, refetch } = useSpaceCustomer();
  const signOut = useSignOut();

  if (customer === undefined) {
    return (
      <OpeningScreen
        brand="company.name"
        failed={isError}
        onRetry={() => {
          void refetch();
        }}
      />
    );
  }
  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <CompanyBrand homePath={HOME_PATH} />
        <button
          type="button"
          className={styles.signOut}
          disabled={signOut.isPending}
          onClick={() => {
            signOut.mutate();
          }}
        >
          <SignOutIcon />
          {t('customerSpace.signOut')}
        </button>
      </header>
      <main>
        {band !== undefined && (
          <div className={styles.band}>
            <div className={styles.bandContent}>{band(customer)}</div>
          </div>
        )}
        <div className={styles.content}>
          {signOut.isError && (
            <p role="alert" className={styles.error}>
              {t('customerSpace.signOutFailed')}
            </p>
          )}
          {children(customer)}
          <SpaceFooter />
        </div>
      </main>
    </div>
  );
}
