import { useTranslation } from 'react-i18next';
import { Navigate } from 'react-router';
import { HOME_PATH } from '../../common/homePath';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { SignOutIcon } from '../../ui/SignOutIcon';
import { OpeningScreen } from '../auth/OpeningScreen';
import { useSession } from '../auth/useSession';
import { useSignOut } from '../auth/useSignOut';
import { CUSTOMER_SIGN_IN_PATH } from '../customersignin/customerSignInPaths';
import styles from './CustomerSpacePage.module.css';
import { InstallationCard } from './InstallationCard';
import { LastAppointment } from './LastAppointment';
import { NextAppointment } from './NextAppointment';
import { SpaceCard, SpaceField } from './SpaceCard';
import { useSpaceCustomer } from './useSpaceCustomer';

/** The space of the signed-in customer; anybody else goes to the customers' sign-in. */
export function CustomerSpacePage() {
  const { data: session } = useSession();
  return session?.signedInAs === 'customer' ? <CustomerSpace /> : <Navigate to={CUSTOMER_SIGN_IN_PATH} replace />;
}

function CustomerSpace() {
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
  const name = [customer.firstName, customer.lastName].filter((part) => part !== undefined).join(' ');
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
        <div className={styles.band}>
          <div className={styles.bandContent}>
            <h1 className={styles.title}>{t('customerSpace.greeting', { name })}</h1>
            <NextAppointment appointment={customer.nextAppointment} address={customer.address} />
          </div>
        </div>
        <div className={styles.content}>
          {signOut.isError && (
            <p role="alert" className={styles.error}>
              {t('customerSpace.signOutFailed')}
            </p>
          )}
          <LastAppointment appointment={customer.lastAppointment} />
          <div className={styles.cards}>
            <SpaceCard title={t('customerSpace.contactDetails')}>
              <SpaceField label={t('customers.field.phone')}>{customer.phone}</SpaceField>
              <SpaceField label={t('customers.field.address')}>{customer.address}</SpaceField>
            </SpaceCard>
            <InstallationCard installation={customer} />
          </div>
        </div>
      </main>
    </div>
  );
}
