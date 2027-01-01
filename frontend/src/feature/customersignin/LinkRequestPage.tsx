import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useAppointmentPurpose } from '../../common/appointmentPurpose';
import { isGmailAddress, isValidEmail, normalizeEmail } from '../../common/email';
import { useCompany } from '../../common/useCompany';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { StepTitle } from '../../ui/StepTitle';
import { ContactLink } from './ContactLink';
import styles from './CustomerSignIn.module.css';
import { CustomerSignInLayout } from './CustomerSignInLayout';
import { CUSTOMER_GOOGLE_SIGN_IN_URL, CUSTOMER_SIGN_IN_PATH } from './customerSignInPaths';
import { EmailField } from './EmailField';
import { TooManyLinksError, useRequestLink } from './useCustomerSignIn';

/**
 * Has a customer receive by email the link to choose their password, the first one or in place of a [forgotten] one:
 * only the email tells a customer that they took the wrong one of the two. What it says never tells whether the address
 * is a customer's: without an email, everybody is asked to write to the company. For a first password, whoever types a
 * Gmail address is told of the sign-in with Google, which needs none.
 */
export function LinkRequestPage({ forgotten = false }: { forgotten?: boolean }) {
  const { t } = useTranslation();
  const formId = useId();
  const { data: company } = useCompany();
  const [email, setEmail] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const requestLink = useRequestLink();
  const { keepPurpose } = useAppointmentPurpose();
  const backPath = keepPurpose(CUSTOMER_SIGN_IN_PATH);
  const contact = company?.email;
  const title = t(forgotten ? 'customerSignIn.link.forgottenTitle' : 'customerSignIn.link.title');

  const found = isValidEmail(email) ? {} : { email: true };
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: ['email'],
    found,
    shown: submitted ? found : {},
    message: () => t('customerSignIn.link.emailInvalid'),
    errorClassName: fieldStyles.error,
  });

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (!focusFirstInvalid()) {
      requestLink.mutate({ email: normalizeEmail(email), forgotten });
    }
  }

  if (requestLink.error instanceof TooManyLinksError) {
    return (
      <CustomerSignInLayout backPath={backPath}>
        <div className={styles.panel}>
          <StepTitle large>{title}</StepTitle>
          <div role="alert" className={styles.notice}>
            <p className={styles.noticeText}>
              {t(contact === undefined ? 'customerSignIn.link.tooMany' : 'customerSignIn.link.tooManyWithContact')}
            </p>
            <ContactLink email={contact} />
          </div>
        </div>
      </CustomerSignInLayout>
    );
  }
  return (
    <CustomerSignInLayout backPath={backPath}>
      <div className={styles.panel}>
        <h2 className={styles.title}>{title}</h2>
        <p className={styles.text}>{t(forgotten ? 'customerSignIn.link.forgottenText' : 'customerSignIn.link.text')}</p>
        <form className={fieldStyles.form} noValidate onSubmit={submit}>
          <EmailField
            described={described('email')}
            autoComplete="email"
            value={email}
            error={errorMessage('email')}
            onChange={(value) => {
              setEmail(value);
              setSubmitted(false);
              requestLink.reset();
            }}
          />
          {!forgotten && !requestLink.isSuccess && isGmailAddress(email) && (
            <div role="status" className={styles.notice}>
              <p className={styles.noticeText}>{t('customerSignIn.link.gmail')}</p>
              <a className={styles.noticeLink} href={keepPurpose(CUSTOMER_GOOGLE_SIGN_IN_URL)}>
                {t('customerSignIn.google.signIn')}
              </a>
            </div>
          )}
          {requestLink.isError && (
            <p role="alert" className={formCard.error}>
              {t('customerSignIn.failed')}
            </p>
          )}
          <button
            type="submit"
            className={requestLink.isSuccess ? buttons.secondary : buttons.primary}
            disabled={requestLink.isPending}
          >
            {t(requestLink.isSuccess ? 'customerSignIn.link.sendAgain' : 'customerSignIn.link.submit')}
          </button>
        </form>
        {requestLink.isSuccess ? (
          <>
            <div role="status" className={styles.notice}>
              <p className={styles.noticeText}>{t('customerSignIn.link.sent')}</p>
              <p className={styles.small}>
                {t(contact === undefined ? 'customerSignIn.link.nothing' : 'customerSignIn.link.nothingWithContact')}
              </p>
            </div>
            <ContactLink email={contact} />
          </>
        ) : (
          <div className={styles.help}>
            <p className={styles.small}>
              {t(contact === undefined ? 'customerSignIn.link.help' : 'customerSignIn.link.helpWithContact')}
            </p>
            <ContactLink email={contact} />
          </div>
        )}
      </div>
    </CustomerSignInLayout>
  );
}
