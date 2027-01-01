import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { forAppointment } from '../../common/appointmentPurpose';
import { HOME_PATH } from '../../common/homePath';
import { telAddress } from '../../common/telAddress';
import { BackButton, BackLink } from '../../ui/Back';
import { PersonIcon } from '../../ui/PersonIcon';
import { PhoneIcon } from '../../ui/PhoneIcon';
import { StepTitle } from '../../ui/StepTitle';
import type { CallbackRequest } from '../callbackform/callbackRequest';
import { CallbackForm } from '../callbackform/CallbackForm';
import { CallbackSent } from '../callbackform/CallbackSent';
import styles from './AppointmentPanel.module.css';

type Step = { name: 'choice' | 'form' } | { name: 'sent'; request: CallbackRequest };

interface AppointmentPanelProps {
  companyPhone: string | undefined;
  /** Where the customers sign in, while they can. */
  customerSignInPath: string | undefined;
}

/**
 * Leads a visitor to an appointment, one step in place of the other: how to ask for it, signed in, by calling or by
 * being called back, then the form for the latter.
 */
export function AppointmentPanel({ companyPhone, customerSignInPath }: AppointmentPanelProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [step, setStep] = useState<Step>({ name: 'choice' });

  switch (step.name) {
    case 'choice':
      return (
        <div className={styles.step}>
          <BackLink to={HOME_PATH} />
          <StepTitle large>{t('home.choice.title')}</StepTitle>
          <div className={styles.choices}>
            {customerSignInPath !== undefined && (
              <Link className={styles.choice} to={forAppointment(customerSignInPath)}>
                <span>
                  <span className={styles.choiceTitle}>{t('home.choice.signIn.title')}</span>
                  <span className={styles.choiceText}>{t('home.choice.signIn.text')}</span>
                </span>
                <PersonIcon />
              </Link>
            )}
            {companyPhone !== undefined && (
              <a className={styles.choice} href={telAddress(companyPhone)}>
                <span>
                  <span className={styles.choiceTitle}>{t('home.choice.call')}</span>
                  <span className={styles.choiceText}>{companyPhone}</span>
                </span>
                <PhoneIcon />
              </a>
            )}
            <button
              type="button"
              className={styles.choice}
              onClick={() => {
                setStep({ name: 'form' });
              }}
            >
              <span>
                <span className={styles.choiceTitle}>{t('home.choice.callback.title')}</span>
                <span className={styles.choiceText}>{t('home.choice.callback.text')}</span>
              </span>
              <svg
                width="20"
                height="20"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M9 5l7 7-7 7" />
              </svg>
            </button>
          </div>
        </div>
      );
    case 'form':
      return (
        <div className={styles.step}>
          <BackButton
            onClick={() => {
              setStep({ name: 'choice' });
            }}
          />
          <CallbackForm
            companyPhone={companyPhone}
            onSent={(request) => {
              setStep({ name: 'sent', request });
            }}
          />
        </div>
      );
    case 'sent':
      return (
        <CallbackSent
          request={step.request}
          onClose={() => {
            void navigate(HOME_PATH);
          }}
        />
      );
  }
}
