import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { passwordError, type PasswordError } from '../../common/password';
import buttons from '../../ui/Button.module.css';
import { DataUse } from '../../ui/DataUse';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { PasswordInput } from '../../ui/PasswordInput';
import { StepTitle } from '../../ui/StepTitle';
import { SuccessIcon } from '../../ui/SuccessIcon';
import styles from './CustomerSignIn.module.css';
import { CustomerSignInLayout } from './CustomerSignInLayout';
import { CUSTOMER_FORGOTTEN_PASSWORD_PATH, CUSTOMER_PASSWORD_PATH, CUSTOMER_SIGN_IN_PATH } from './customerSignInPaths';
import { LinkRequestPage } from './LinkRequestPage';
import { LinkNotValidError, useChoosePassword } from './useCustomerSignIn';

/**
 * Has a customer choose their password, the first one or in place of a [forgotten] one, with the token of the link
 * received by email, after the # of the address. Without a token, the customer asks for that link.
 */
export function PasswordPage({ forgotten = false }: { forgotten?: boolean }) {
  const token = useLocation().hash.slice(1);
  if (token === '') {
    return <LinkRequestPage forgotten={forgotten} />;
  }
  return (
    <CustomerSignInLayout backPath={CUSTOMER_SIGN_IN_PATH}>
      {/* Another link opened in the same tab starts again. */}
      <PasswordForm key={token} token={token} forgotten={forgotten} />
    </CustomerSignInLayout>
  );
}

const FIELD_ORDER = ['password', 'repeated'] as const;
type Field = (typeof FIELD_ORDER)[number];

function validate(values: Record<Field, string>): Partial<Record<Field, PasswordError | 'different'>> {
  const error = passwordError(values.password);
  return {
    ...(error !== undefined && { password: error }),
    ...(values.repeated !== values.password && { repeated: 'different' }),
  };
}

/** A first password also comes with what the data is for; whoever has [forgotten] theirs already has the account. */
function PasswordForm({ token, forgotten }: { token: string; forgotten: boolean }) {
  const { t } = useTranslation();
  const formId = useId();
  const [values, setValues] = useState({ password: '', repeated: '' });
  const [submitted, setSubmitted] = useState(false);
  const choosePassword = useChoosePassword(token);
  const found = validate(values);
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: submitted ? found : {},
    message: (error) => t(`customerSignIn.password.error.${error}`),
    errorClassName: fieldStyles.error,
  });
  const ruleId = `${formId}-rule`;

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (!focusFirstInvalid()) {
      choosePassword.mutate(values.password);
    }
  }

  function passwordField(name: Field, hintId?: string) {
    const field = described(name);
    return (
      <>
        <label htmlFor={field.id} className={fieldStyles.label}>
          {t(`customerSignIn.password.${name}`)}
        </label>
        <PasswordInput
          id={field.id}
          autoComplete="new-password"
          value={values[name]}
          invalid={field['aria-invalid']}
          describedBy={[field['aria-describedby'], hintId].filter((id) => id !== undefined).join(' ') || undefined}
          onChange={(value) => {
            setValues({ ...values, [name]: value });
          }}
        />
        {errorMessage(name)}
      </>
    );
  }

  if (choosePassword.isSuccess) {
    return (
      <div className={styles.panel}>
        <SuccessIcon />
        <StepTitle large>{t('customerSignIn.password.savedTitle')}</StepTitle>
        <p className={styles.text}>{t('customerSignIn.password.savedText')}</p>
        <Link className={`${buttons.primary} ${styles.action}`} to={CUSTOMER_SIGN_IN_PATH}>
          {t('customerSignIn.signIn.submit')}
        </Link>
      </div>
    );
  }
  if (choosePassword.error instanceof LinkNotValidError) {
    return <LinkNotValid linkPath={forgotten ? CUSTOMER_FORGOTTEN_PASSWORD_PATH : CUSTOMER_PASSWORD_PATH} />;
  }
  return (
    <form className={styles.panel} noValidate onSubmit={submit}>
      <h2 className={styles.title}>{t('customerSignIn.password.title')}</h2>
      <div className={fieldStyles.field}>
        {passwordField('password', ruleId)}
        <p id={ruleId} className={fieldStyles.hint}>
          {t('customerSignIn.password.rule')}
        </p>
      </div>
      <div className={fieldStyles.field}>{passwordField('repeated')}</div>
      {!forgotten && <DataUse textKey="customerSignIn.password.dataUse" />}
      {choosePassword.isError && (
        <p role="alert" className={formCard.error}>
          {t('customerSignIn.failed')}
        </p>
      )}
      <button type="submit" className={buttons.primary} disabled={choosePassword.isPending}>
        {t('customerSignIn.password.submit')}
      </button>
    </form>
  );
}

/** The link was used, or is too old: leads back to where another one is asked for, at [linkPath]. */
function LinkNotValid({ linkPath }: { linkPath: string }) {
  const { t } = useTranslation();
  return (
    <div className={styles.panel}>
      <StepTitle large>{t('customerSignIn.notValid.title')}</StepTitle>
      <p className={styles.text}>{t('customerSignIn.notValid.text')}</p>
      <Link className={`${buttons.primary} ${styles.action}`} to={linkPath}>
        {t('customerSignIn.notValid.again')}
      </Link>
    </div>
  );
}
