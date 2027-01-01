import type { ReactNode } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { useCompany } from '../../common/useCompany';
import { LegalPage } from './LegalPage';
import styles from './PrivacyPolicyPage.module.css';

const COMPLAINT_URL = 'https://www.cnil.fr/fr/plaintes';
const ESSENTIALS = ['why', 'period', 'never'] as const;
const USES = ['callback', 'customer', 'account', 'site'] as const;
const RECIPIENTS = ['google', 'neon', 'ign'] as const;
const RIGHTS = ['access', 'erasure', 'restriction', 'portability', 'death'] as const;

/**
 * How the data of the visitors and customers is used: docs/PERSONAL_DATA.md in plain words, to change with it. The
 * address to write to is the one that the administrators set; without it, the postal address remains.
 */
export function PrivacyPolicyPage() {
  const { t } = useTranslation();
  const { data: company } = useCompany();
  const email = company?.email;
  return (
    <LegalPage title={t('privacy.title')} subtitle={t('privacy.updated')}>
      <section className={styles.essentials}>
        <h2 className={styles.essentialsTitle}>{t('privacy.essentials.title')}</h2>
        <div className={styles.points}>
          {ESSENTIALS.map((point) => (
            <Point key={point} title={t(`privacy.essentials.${point}.title`)}>
              {t(`privacy.essentials.${point}.text`)}
            </Point>
          ))}
          <Point title={t('privacy.essentials.rights.title')}>
            <WithEmail
              email={email}
              textKey="privacy.essentials.rights.text"
              otherwise="privacy.essentials.rights.textWithoutEmail"
            />
          </Point>
        </div>
      </section>
      <div className={styles.card}>
        <Part title={t('privacy.controller.title')} open>
          <p>
            {t('legal.publisher.identity')}, {t('legal.publisher.address')}.
          </p>
          <p>
            <WithEmail
              email={email}
              textKey="privacy.controller.contact"
              otherwise="privacy.controller.contactWithoutEmail"
            />
          </p>
        </Part>
        <Part title={t('privacy.uses.title')}>
          {USES.map((use) => (
            <Use key={use} use={use} />
          ))}
        </Part>
        <Part title={t('privacy.recipients.title')}>
          <p>{t('privacy.recipients.text')}</p>
          <ul>
            {RECIPIENTS.map((recipient) => (
              <li key={recipient}>
                <Trans i18nKey={`privacy.recipients.${recipient}`} components={{ name: <strong /> }} />
              </li>
            ))}
          </ul>
        </Part>
        <Part title={t('privacy.transfers.title')}>
          <p>{t('privacy.transfers.places')}</p>
          <p>{t('privacy.transfers.safeguards')}</p>
        </Part>
        <Part title={t('privacy.cookies.title')}>
          <p>{t('privacy.cookies.text')}</p>
        </Part>
        <Part title={t('privacy.rights.title')}>
          <p>{t('privacy.rights.intro')}</p>
          <ul>
            {RIGHTS.map((right) => (
              <li key={right}>{t(`privacy.rights.${right}`)}</li>
            ))}
          </ul>
          <p>
            <WithEmail email={email} textKey="privacy.rights.how" otherwise="privacy.rights.howWithoutEmail" />
          </p>
          <p>{t('privacy.rights.afterwards')}</p>
        </Part>
        <Part title={t('privacy.complaint.title')}>
          <p>
            <Trans i18nKey="privacy.complaint.text" components={{ cnil: <TextLink to={COMPLAINT_URL} /> }} />
          </p>
        </Part>
      </div>
    </LegalPage>
  );
}

function Point({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <h3 className={styles.pointTitle}>{title}</h3>
      <p className={styles.text}>{children}</p>
    </div>
  );
}

/** A part that unfolds under its title. */
function Part({ title, open = false, children }: { title: string; open?: boolean; children: ReactNode }) {
  return (
    <details className={styles.part} open={open}>
      <summary className={styles.summary}>
        <h2 className={styles.partTitle}>{title}</h2>
        <svg className={styles.arrow} viewBox="0 0 24 24" aria-hidden="true">
          <path d="M6 9l6 6 6-6" />
        </svg>
      </summary>
      <div className={styles.body}>{children}</div>
    </details>
  );
}

/** What is used in one situation of the reader, why and for how long. */
function Use({ use }: { use: (typeof USES)[number] }) {
  const { t } = useTranslation();
  return (
    <section>
      <h3 className={styles.useTitle}>{t(`privacy.uses.${use}.title`)}</h3>
      <dl className={styles.lines}>
        <dt>{t('privacy.uses.data')}</dt>
        <dd>{t(`privacy.uses.${use}.data`)}</dd>
        <dt>{t('privacy.uses.purpose')}</dt>
        <dd>
          {t(`privacy.uses.${use}.purpose`)} <span className={styles.aside}>{t(`privacy.uses.${use}.basis`)}</span>
        </dd>
        <dt>{t('privacy.uses.period')}</dt>
        <dd>{t(`privacy.uses.${use}.period`)}</dd>
      </dl>
      {use !== 'site' && <p className={styles.note}>{t(`privacy.uses.${use}.note`)}</p>}
    </section>
  );
}

interface WithEmailProps {
  email: string | undefined;
  /** The text that gives the address, and the one shown until it is known or when none is set. */
  textKey: 'privacy.essentials.rights.text' | 'privacy.controller.contact' | 'privacy.rights.how';
  otherwise:
    | 'privacy.essentials.rights.textWithoutEmail'
    | 'privacy.controller.contactWithoutEmail'
    | 'privacy.rights.howWithoutEmail';
}

function WithEmail({ email, textKey, otherwise }: WithEmailProps) {
  const { t } = useTranslation();
  return email === undefined ? (
    t(otherwise)
  ) : (
    <Trans i18nKey={textKey} values={{ email }} components={{ email: <TextLink to={`mailto:${email}`} /> }} />
  );
}

/** Its text comes from the translation around it. */
function TextLink({ to, children }: { to: string; children?: ReactNode }) {
  return (
    <a className={styles.link} href={to}>
      {children}
    </a>
  );
}
