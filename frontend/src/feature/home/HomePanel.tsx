import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { telAddress } from '../../common/telAddress';
import buttons from '../../ui/Button.module.css';
import { PhoneIcon } from '../../ui/PhoneIcon';
import { StepTitle } from '../../ui/StepTitle';
import type { CallbackRequest } from '../callbackform/callbackRequest';
import { CallbackForm } from '../callbackform/CallbackForm';
import { CallbackSent } from '../callbackform/CallbackSent';
import styles from './HomePanel.module.css';

/** The arrows, in the color of the text around. */
const ICON = {
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 2,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
} as const;

/** What the panel shows; `closed` is the start, once the visitor came back to it. */
type Step = { name: 'start' | 'closed' | 'choice' | 'form' } | { name: 'sent'; request: CallbackRequest };

/** Leads a visitor to an appointment, one step in place of the other: a button, how to ask for it, then the form. */
export function HomePanel({ companyPhone }: { companyPhone: string | undefined }) {
  const { t } = useTranslation();
  const [step, setStep] = useState<Step>({ name: 'start' });

  function backTo(name: 'closed' | 'choice') {
    return (
      <button
        type="button"
        className={styles.back}
        onClick={() => {
          setStep({ name });
        }}
      >
        <svg {...ICON} width="18" height="18">
          <path d="M15 5l-7 7 7 7" />
        </svg>
        {t('home.panel.back')}
      </button>
    );
  }

  switch (step.name) {
    case 'choice':
      return (
        <div className={styles.step}>
          {backTo('closed')}
          <StepTitle>{t('home.panel.choiceTitle')}</StepTitle>
          <div className={styles.choices}>
            <button
              type="button"
              className={styles.choice}
              onClick={() => {
                setStep({ name: 'form' });
              }}
            >
              <span>
                <span className={styles.choiceTitle}>{t('home.panel.newCustomer.title')}</span>
                <span className={styles.choiceText}>{t('home.panel.newCustomer.text')}</span>
              </span>
              <svg {...ICON} width="20" height="20">
                <path d="M9 5l7 7-7 7" />
              </svg>
            </button>
            {companyPhone !== undefined && (
              <a className={styles.choice} href={telAddress(companyPhone)}>
                <span>
                  <span className={styles.choiceTitle}>{t('home.panel.call')}</span>
                  <span className={styles.choiceText}>{companyPhone}</span>
                </span>
                <PhoneIcon />
              </a>
            )}
          </div>
        </div>
      );
    case 'form':
      return (
        <div className={styles.step}>
          {backTo('choice')}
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
            setStep({ name: 'closed' });
          }}
        />
      );
    default:
      return (
        <div className={styles.start}>
          <h2 className={styles.title}>{t('home.panel.title')}</h2>
          <p className={styles.text}>{t('home.panel.text')}</p>
          <button
            type="button"
            className={buttons.primaryLarge}
            // Back from another step, whose button is gone, the focus goes on from here; not when the page opens.
            autoFocus={step.name === 'closed'}
            onClick={() => {
              setStep({ name: 'choice' });
            }}
          >
            {t('home.panel.open')}
          </button>
        </div>
      );
  }
}
