import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, Navigate, useSearchParams } from 'react-router';
import { useAppointmentPurpose } from '../../common/appointmentPurpose';
import { isValidEmail, normalizeEmail } from '../../common/email';
import { HOME_PATH } from '../../common/homePath';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { PasswordInput } from '../../ui/PasswordInput';
import { useSession } from '../auth/useSession';
import { APPOINTMENT_REQUEST_PATH, CUSTOMER_SPACE_PATH } from '../customerspace/customerSpacePaths';
import styles from './CustomerSignIn.module.css';
import { CustomerSignInLayout } from './CustomerSignInLayout';
import { CUSTOMER_FORGOTTEN_PASSWORD_PATH, CUSTOMER_PASSWORD_PATH } from './customerSignInPaths';
import { EmailField } from './EmailField';
import { GoogleSignIn } from './GoogleSignIn';
import { TooManyAttemptsError, useSignInCustomer, WrongCredentialsError } from './useCustomerSignIn';

const FIELD_ORDER = ['email', 'password'] as const;
type Field = (typeof FIELD_ORDER)[number];

function failureKey(error: Error) {
  if (error instanceof WrongCredentialsError) {
    return 'customerSignIn.signIn.wrong';
  }
  return error instanceof TooManyAttemptsError ? 'customerSignIn.signIn.tooMany' : 'customerSignIn.failed';
}

/**
 * The sign-in of the customers, with Google or with a password. One already signed in goes on to their space, or to the
 * free slots when they came for an appointment; one without a password yet, or who forgot it, is led to where they
 * choose one.
 */
export function CustomerSignInPage() {
  const { t } = useTranslation();
  const formId = useId();
  const [searchParams] = useSearchParams();
  const { wantsAppointment, keepPurpose } = useAppointmentPurpose();
  const { data: session } = useSession();
  const [values, setValues] = useState({ email: '', password: '' });
  const [submitted, setSubmitted] = useState(false);
  const signIn = useSignInCustomer();

  const found: Partial<Record<Field, Field>> = {
    ...(!isValidEmail(values.email) && { email: 'email' }),
    ...(values.password === '' && { password: 'password' }),
  };
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: submitted ? found : {},
    message: (field) => t(`customerSignIn.signIn.missing.${field}`),
    errorClassName: fieldStyles.error,
  });
  const password = described('password');

  function change(name: Field, value: string) {
    setValues({ ...values, [name]: value });
    setSubmitted(false);
    signIn.reset();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (!focusFirstInvalid()) {
      signIn.mutate({ email: normalizeEmail(values.email), password: values.password });
    }
  }

  if (session?.signedInAs === 'customer') {
    return <Navigate to={wantsAppointment ? APPOINTMENT_REQUEST_PATH : CUSTOMER_SPACE_PATH} replace />;
  }
  return (
    <CustomerSignInLayout backPath={keepPurpose(HOME_PATH)}>
      <div className={styles.panel}>
        <h2 className={styles.title}>{t('customerSignIn.signIn.title')}</h2>
        <GoogleSignIn error={searchParams.get('erreur')} />
        <form className={fieldStyles.form} noValidate onSubmit={submit}>
          <EmailField
            described={described('email')}
            autoComplete="username"
            value={values.email}
            error={errorMessage('email')}
            onChange={(value) => {
              change('email', value);
            }}
          />
          <div className={fieldStyles.field}>
            <label htmlFor={password.id} className={fieldStyles.label}>
              {t('customerSignIn.password.password')}
            </label>
            <PasswordInput
              id={password.id}
              autoComplete="current-password"
              value={values.password}
              invalid={password['aria-invalid']}
              describedBy={password['aria-describedby']}
              onChange={(value) => {
                change('password', value);
              }}
            />
            {errorMessage('password')}
          </div>
          {signIn.isError && (
            <p role="alert" className={formCard.error}>
              {t(failureKey(signIn.error))}
            </p>
          )}
          <button type="submit" className={buttons.primary} disabled={signIn.isPending}>
            {t('customerSignIn.signIn.submit')}
          </button>
          <Link className={styles.forgotten} to={keepPurpose(CUSTOMER_FORGOTTEN_PASSWORD_PATH)}>
            {t('customerSignIn.signIn.forgotten')}
          </Link>
        </form>
        <p className={styles.first}>
          {t('customerSignIn.signIn.first.title')}
          <Link className={styles.firstLink} to={keepPurpose(CUSTOMER_PASSWORD_PATH)}>
            {t('customerSignIn.signIn.first.activate')}
          </Link>
        </p>
      </div>
    </CustomerSignInLayout>
  );
}
