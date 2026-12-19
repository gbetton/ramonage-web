import { useTranslation } from 'react-i18next';
import { Navigate, useSearchParams } from 'react-router';
import { AppLogo } from '../shell/AppLogo';
import { GmailIcon } from './GmailIcon';
import styles from './SignInPage.module.css';
import { useCurrentAdmin } from './useCurrentAdmin';

/** Starts the Google sign-in on the back end, which comes back to "/" or, on failure, to this screen. */
const GOOGLE_SIGN_IN_URL = '/oauth2/authorization/google';

/** The longest email address allowed (RFC 5321). */
const MAX_EMAIL_LENGTH = 254;

/** A single address such as `name@domain.tld`, without spaces or line breaks. */
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * The refused account named in the `compte` parameter, if it looks like an email address. Anybody can write this
 * parameter in a link, so any other text is ignored rather than shown in the alert.
 */
function refusedAccount(account: string | null): string | null {
  return account !== null && account.length <= MAX_EMAIL_LENGTH && EMAIL_PATTERN.test(account) ? account : null;
}

/** Why the last sign-in failed, as the back end tells it in the `erreur` parameter. */
function SignInError({ error, account }: { error: string; account: string | null }) {
  const { t } = useTranslation();

  if (error === 'acces-refuse') {
    return (
      <div role="alert" className={styles.alert}>
        <strong className={styles.alertTitle}>{t('signIn.accessDenied.title')}</strong>
        {account === null ? t('signIn.accessDenied.text') : t('signIn.accessDenied.textWithAccount', { account })}
      </div>
    );
  }
  if (error === 'autorisations') {
    return (
      <div role="alert" className={styles.alert}>
        <strong className={styles.alertTitle}>{t('signIn.missingPermissions.title')}</strong>
        {account === null
          ? t('signIn.missingPermissions.text')
          : t('signIn.missingPermissions.textWithAccount', { account })}
      </div>
    );
  }
  if (error === 'trop-de-tentatives') {
    return (
      <div role="alert" className={styles.alert}>
        <strong className={styles.alertTitle}>{t('signIn.tooManyAttempts.title')}</strong>
        {t('signIn.tooManyAttempts.text')}
      </div>
    );
  }
  return (
    <div role="alert" className={styles.alert}>
      <strong className={styles.alertTitle}>{t('signIn.failed.title')}</strong>
      {t('signIn.failed.text')}
    </div>
  );
}

export function SignInPage() {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const { data: admin } = useCurrentAdmin();
  const error = searchParams.get('erreur');

  if (admin) {
    return <Navigate to="/" replace />;
  }
  return (
    <main className={styles.page}>
      <div className={styles.brand}>
        <AppLogo size={40} />
        <span className={styles.appName}>{t('app.title')}</span>
      </div>
      <div className={styles.card}>
        <h1 className={styles.title}>{t('signIn.title')}</h1>
        <p className={styles.intro}>{t('signIn.intro')}</p>
        {/* A link, not a fetch: the browser itself goes to Google and back. */}
        <a className={styles.gmail} href={GOOGLE_SIGN_IN_URL}>
          <GmailIcon />
          {t('signIn.gmail')}
        </a>
        {error !== null && <SignInError error={error} account={refusedAccount(searchParams.get('compte'))} />}
      </div>
      <p className={styles.footer}>{t('signIn.footer')}</p>
    </main>
  );
}
