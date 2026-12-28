import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidEmail, MAX_EMAIL_LENGTH, normalizeEmail } from '../../common/email';
import { useCompany } from '../../common/useCompany';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { StepTitle } from '../../ui/StepTitle';
import textField from '../../ui/TextField.module.css';
import { ContactLink } from './ContactLink';
import styles from './CustomerSignIn.module.css';
import { CustomerSignInLayout } from './CustomerSignInLayout';
import { TooManyLinksError, useRequestLink } from './useCustomerSignIn';

/**
 * Has a customer receive by email the link to choose their password. What it says never tells whether the address is a
 * customer's: without an email, everybody is asked to write to the company.
 */
export function LinkRequestPage() {
  const { t } = useTranslation();
  const formId = useId();
  const { data: company } = useCompany();
  const [email, setEmail] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const requestLink = useRequestLink();
  const contact = company?.email;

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
      requestLink.mutate(normalizeEmail(email));
    }
  }

  if (requestLink.error instanceof TooManyLinksError) {
    return (
      <CustomerSignInLayout>
        <div className={styles.panel}>
          <StepTitle large>{t('customerSignIn.link.title')}</StepTitle>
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
    <CustomerSignInLayout>
      <div className={styles.panel}>
        <h2 className={styles.title}>{t('customerSignIn.link.title')}</h2>
        <p className={styles.text}>{t('customerSignIn.link.text')}</p>
        <form className={fieldStyles.form} noValidate onSubmit={submit}>
          <div className={fieldStyles.field}>
            <label htmlFor={`${formId}-email`} className={fieldStyles.label}>
              {t('customerSignIn.link.email')}
            </label>
            <input
              type="email"
              className={textField.input}
              autoComplete="email"
              required
              maxLength={MAX_EMAIL_LENGTH}
              value={email}
              onChange={(event) => {
                setEmail(event.target.value);
                setSubmitted(false);
                requestLink.reset();
              }}
              {...described('email')}
            />
            {errorMessage('email')}
          </div>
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
