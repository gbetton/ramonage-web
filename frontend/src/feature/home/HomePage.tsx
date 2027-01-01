import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, Navigate } from 'react-router';
import { forAppointment, useAppointmentPurpose } from '../../common/appointmentPurpose';
import { HOME_PATH } from '../../common/homePath';
import { useCompany } from '../../common/useCompany';
import { Activities } from '../../ui/Activities';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { CompanyPanelLayout } from '../../ui/CompanyPanelLayout';
import { CompanyTitle } from '../../ui/CompanyTitle';
import { PersonIcon } from '../../ui/PersonIcon';
import { SiteFooter } from '../../ui/SiteFooter';
import { SIGN_IN_PATH } from '../auth/signInPath';
import { useSession } from '../auth/useSession';
import { AppointmentPanel } from './AppointmentPanel';
import styles from './HomePage.module.css';

/**
 * The public page of the company, shown while the public site is open (see RequirePublicSite). An administrator already
 * signed in goes on to the app, at [appPath]. It leads to an appointment, in a panel with an address of its own, and,
 * while the customer accounts are open, to the customers' sign-in, at [customerSignInPath].
 */
export function HomePage({ appPath, customerSignInPath }: { appPath: string; customerSignInPath: string }) {
  const { data: session } = useSession();
  // Asked before the panel opens, which then shows the phone number at once.
  const { data: company } = useCompany();
  const { wantsAppointment } = useAppointmentPurpose();
  const [panelSeen, setPanelSeen] = useState(wantsAppointment);
  if (wantsAppointment && !panelSeen) {
    setPanelSeen(true);
  }
  const openSignInPath = session?.customerAccountOpen === true ? customerSignInPath : undefined;

  if (session?.signedInAs === 'administrator') {
    return <Navigate to={appPath} replace />;
  }
  return wantsAppointment ? (
    <CompanyPanelLayout adminSignInPath={SIGN_IN_PATH}>
      <AppointmentPanel companyPhone={company?.phone} customerSignInPath={openSignInPath} />
    </CompanyPanelLayout>
  ) : (
    <Start customerSignInPath={openSignInPath} backFromPanel={panelSeen} />
  );
}

interface StartProps {
  customerSignInPath: string | undefined;
  /** The button that led to the panel then gets the focus, since what had it is gone; not when the page opens. */
  backFromPanel: boolean;
}

/** What the page shows first, all on the dark background. */
function Start({ customerSignInPath, backFromPanel }: StartProps) {
  const { t } = useTranslation();
  return (
    <main className={styles.page}>
      <div className={styles.brand}>
        <CompanyBrand />
      </div>
      <div className={styles.title}>
        <CompanyTitle />
      </div>
      <div className={styles.actions}>
        {customerSignInPath !== undefined && (
          <Link className={styles.customerSpace} to={customerSignInPath}>
            <PersonIcon />
            {t('home.customerSpace')}
          </Link>
        )}
        <Link
          ref={backFromPanel ? focusElement : undefined}
          className={styles.appointment}
          to={forAppointment(HOME_PATH)}
        >
          {t('home.appointment')}
        </Link>
      </div>
      <div className={styles.activities}>
        <Activities />
      </div>
      <SiteFooter adminSignInPath={SIGN_IN_PATH} dark />
    </main>
  );
}

/** Kept out of the component, so that it is only called as the link shows. */
function focusElement(element: HTMLElement | null) {
  element?.focus();
}
