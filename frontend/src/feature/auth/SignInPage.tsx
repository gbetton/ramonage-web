import { useTranslation } from 'react-i18next';
import { Link, Navigate, useSearchParams } from 'react-router';
import { useLongWait } from '../../common/useLongWait';
import { BrandScreen } from '../../ui/BrandScreen';
import brandScreen from '../../ui/BrandScreen.module.css';
import buttons from '../../ui/Button.module.css';
import darkLink from '../../ui/DarkLink.module.css';
import { GoogleIcon } from '../../ui/GoogleIcon';
import spinner from '../../ui/Spinner.module.css';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './SignInPage.module.css';
import { useCurrentAdmin } from './useCurrentAdmin';
import { useSession } from './useSession';

/** Starts the Google sign-in on the back end, which comes back to the app or, on failure, to this screen. */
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

/**
 * The sign-in of the administrators. One already signed in goes on to the app, at [appPath]; anybody else can go back to
 * the public home page, at [homePath], once the server has told that the public site is open.
 */
export function SignInPage({ appPath, homePath }: { appPath: string; homePath: string }) {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const { data: admin, isPending, isError, isFetching, refetch } = useCurrentAdmin();
  const { data: session } = useSession();
  const longWait = useLongWait(isFetching);
  // The link goes through the back end: it is offered once the server has answered, and withdrawn if it falls asleep.
  const waiting = isPending || longWait || (isError && isFetching);
  const unreachable = isError && !waiting;
  const error = searchParams.get('erreur');

  if (admin) {
    return <Navigate to={appPath} replace />;
  }
  return (
    <BrandScreen brand="app.title">
      <div className={brandScreen.card}>
        <h1 className={styles.title}>{t('signIn.title')}</h1>
        <p className={styles.intro}>{t('signIn.intro')}</p>
        {unreachable ? (
          <button
            type="button"
            className={buttons.light}
            onClick={() => {
              void refetch();
            }}
          >
            {t('server.retry')}
          </button>
        ) : waiting ? (
          <button type="button" className={styles.googleWaiting} disabled>
            <span className={spinner.onDark} aria-hidden="true" />
            {t('signIn.google')}
          </button>
        ) : (
          // A link, not a fetch: the browser itself goes to Google and back.
          <a className={styles.google} href={GOOGLE_SIGN_IN_URL}>
            <GoogleIcon />
            {t('signIn.google')}
          </a>
        )}
        {/* Always there, so that screen readers announce the message when it comes. */}
        <p role="status" className={longWait ? styles.waking : hidden.visuallyHidden}>
          {longWait && t('server.waking')}
        </p>
        {unreachable && (
          <div role="alert" className={styles.alert}>
            <strong className={styles.alertTitle}>{t('server.unreachable.title')}</strong>
            {t('server.unreachable.text')}
          </div>
        )}
        {error !== null && !unreachable && (
          <SignInError error={error} account={refusedAccount(searchParams.get('compte'))} />
        )}
      </div>
      <p className={styles.footer}>{t('signIn.footer')}</p>
      {session?.publicSiteOpen === true && (
        <Link className={darkLink.link} to={homePath}>
          {t('signIn.backHome')}
        </Link>
      )}
    </BrandScreen>
  );
}
