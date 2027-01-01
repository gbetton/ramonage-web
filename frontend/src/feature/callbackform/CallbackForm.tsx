import { useId, useState, type SubmitEvent } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { MAX_FRENCH_PHONE_LENGTH } from '../../common/frenchPhone';
import { PRIVACY_POLICY_PATH } from '../../common/privacyPolicyPath';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { PhoneInput } from '../../ui/PhoneInput';
import { StepTitle } from '../../ui/StepTitle';
import textField from '../../ui/TextField.module.css';
import textLink from '../../ui/TextLink.module.css';
import hidden from '../../ui/VisuallyHidden.module.css';
import { ServiceChoice } from '../../ui/ServiceChoice';
import { TownInput } from '../address/TownInput';
import {
  EMPTY_REQUEST,
  FIELD_ORDER,
  MAX_NAME_LENGTH,
  MAX_TOWN_LENGTH,
  trimmed,
  validateCallback,
  type CallbackError,
  type CallbackRequest,
} from './callbackRequest';
import styles from './CallbackForm.module.css';
import { InsertChoice } from './InsertChoice';
import { TooManyRequests } from './TooManyRequests';
import { TooManyRequestsError, useRequestCallback } from './useRequestCallback';

interface CallbackFormProps {
  /** The number of the company, offered when sending fails; undefined when none is known. */
  companyPhone: string | undefined;
  /** Called with the request once it is stored. */
  onSent: (request: CallbackRequest) => void;
}

/** Asks a visitor for what they need, their name, a phone number and a town, to be called back. What is typed stays when sending fails. */
export function CallbackForm({ companyPhone, onSent }: CallbackFormProps) {
  const { t } = useTranslation();
  const formId = useId();
  const [values, setValues] = useState(EMPTY_REQUEST);
  const [trap, setTrap] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const requestCallback = useRequestCallback();
  const tooMany = requestCallback.error instanceof TooManyRequestsError;
  const found = validateCallback(values);
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: submitted ? found : {},
    message: (error: CallbackError) => t(`callback.error.${error}`),
    errorClassName: fieldStyles.error,
  });
  const services = described('services');
  const phone = described('phone');
  const town = described('town');
  const phoneHintId = `${formId}-phone-hint`;

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (focusFirstInvalid()) {
      return;
    }
    const request = trimmed(values);
    requestCallback.mutate(trap === '' ? request : { ...request, subject: trap }, {
      onSuccess: () => {
        onSent(request);
      },
    });
  }

  function textInput(name: 'lastName' | 'firstName', autoComplete: string) {
    return (
      <div className={fieldStyles.field}>
        <label htmlFor={`${formId}-${name}`} className={fieldStyles.label}>
          {t(`callback.${name}`)}
        </label>
        <input
          type="text"
          className={textField.input}
          autoComplete={autoComplete}
          required
          maxLength={MAX_NAME_LENGTH}
          value={values[name]}
          onChange={(event) => {
            setValues({ ...values, [name]: event.target.value });
          }}
          {...described(name)}
        />
        {errorMessage(name)}
      </div>
    );
  }

  return (
    <form className={fieldStyles.form} noValidate onSubmit={submit}>
      <div className={styles.intro}>
        <StepTitle>{t('callback.title')}</StepTitle>
        <p className={styles.text}>{t('callback.text')}</p>
      </div>
      <ServiceChoice
        legend={t('callback.servicesQuestion')}
        hint={t('callback.servicesHint')}
        id={services.id}
        selected={values.services}
        invalid={services['aria-invalid']}
        describedBy={services['aria-describedby']}
        error={errorMessage('services')}
        onChange={(chosen) => {
          setValues({ ...values, services: chosen });
        }}
        sweepingDetails={
          <InsertChoice
            selected={values.inserts}
            onChange={(inserts) => {
              setValues({ ...values, inserts });
            }}
          />
        }
      />
      {textInput('lastName', 'family-name')}
      {textInput('firstName', 'given-name')}
      <div className={fieldStyles.field}>
        <label htmlFor={phone.id} className={fieldStyles.label}>
          {t('callback.phone')}
        </label>
        <PhoneInput
          id={phone.id}
          value={values.phone}
          maxLength={MAX_FRENCH_PHONE_LENGTH}
          required
          autoComplete="tel"
          invalid={phone['aria-invalid']}
          describedBy={[phone['aria-describedby'], phoneHintId].filter((id) => id !== undefined).join(' ')}
          onChange={(value) => {
            setValues({ ...values, phone: value });
          }}
        />
        <p id={phoneHintId} className={fieldStyles.hint}>
          {t('callback.phoneHint')}
        </p>
        {errorMessage('phone')}
      </div>
      <div className={fieldStyles.field}>
        <label htmlFor={town.id} className={fieldStyles.label}>
          {t('callback.town')}
        </label>
        <TownInput
          id={town.id}
          value={values.town}
          maxLength={MAX_TOWN_LENGTH}
          invalid={town['aria-invalid']}
          describedBy={town['aria-describedby']}
          onChange={(value) => {
            setValues({ ...values, town: value });
          }}
        />
        {errorMessage('town')}
      </div>
      {/* Only a robot fills this field in, and the back end then refuses the request. It is moved out of sight rather
          than not displayed, which some robots notice, and inert, so that neither the keyboard nor a screen reader
          reaches it. */}
      <div className={hidden.visuallyHidden} inert>
        <label htmlFor={`${formId}-subject`}>{t('callback.trap')}</label>
        <input
          id={`${formId}-subject`}
          name="subject"
          type="text"
          autoComplete="off"
          value={trap}
          onChange={(event) => {
            setTrap(event.target.value);
          }}
        />
      </div>
      {/* The policy opens in a new tab, so that what is typed in the form stays. */}
      <p className={styles.dataUse}>
        <Trans
          i18nKey="callback.dataUse"
          components={{ policy: <Link to={PRIVACY_POLICY_PATH} target="_blank" className={textLink.link} /> }}
        />
      </p>
      {tooMany && <TooManyRequests companyPhone={companyPhone} />}
      {requestCallback.isError && !tooMany && (
        <p role="alert" className={formCard.error}>
          {companyPhone === undefined ? t('callback.failed') : t('callback.failedWithPhone', { phone: companyPhone })}
        </p>
      )}
      <button type="submit" className={buttons.primary} disabled={requestCallback.isPending}>
        {t('callback.submit')}
      </button>
    </form>
  );
}
