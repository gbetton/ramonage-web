import { useTranslation } from 'react-i18next';
import { useAppointmentPurpose } from '../../common/appointmentPurpose';
import { useCompany } from '../../common/useCompany';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { GoogleIcon } from '../../ui/GoogleIcon';
import { ContactLink } from './ContactLink';
import styles from './CustomerSignIn.module.css';
import { CUSTOMER_GOOGLE_SIGN_IN_URL } from './customerSignInPaths';

/** Why the last sign-in with Google failed, as the back end tells it in the `erreur` parameter. */
function GoogleSignInError({ error }: { error: string }) {
  const { t } = useTranslation();
  const { data: company } = useCompany();
  const contact = company?.email;

  if (error === 'compte-inconnu') {
    return (
      <div role="alert" className={styles.notice}>
        <strong className={styles.noticeText}>{t('customerSignIn.google.unknown.title')}</strong>
        <p className={styles.noticeText}>
          {t(
            contact === undefined
              ? 'customerSignIn.google.unknown.text'
              : 'customerSignIn.google.unknown.textWithContact',
          )}
        </p>
        <ContactLink email={contact} />
      </div>
    );
  }
  return (
    <p role="alert" className={formCard.error}>
      {t(error === 'trop-de-tentatives' ? 'customerSignIn.signIn.tooMany' : 'customerSignIn.failed')}
    </p>
  );
}

/** The sign-in of the customers with Google, above the one with a password, with the [error] of the last one. */
export function GoogleSignIn({ error }: { error: string | null }) {
  const { t } = useTranslation();
  const { keepPurpose } = useAppointmentPurpose();
  return (
    <>
      {error !== null && <GoogleSignInError error={error} />}
      {/* A link, not a fetch: the browser itself goes to Google and back. */}
      <a className={`${buttons.secondary} ${styles.action}`} href={keepPurpose(CUSTOMER_GOOGLE_SIGN_IN_URL)}>
        <GoogleIcon />
        {t('customerSignIn.google.signIn')}
      </a>
      <p className={styles.or}>{t('customerSignIn.google.or')}</p>
    </>
  );
}
