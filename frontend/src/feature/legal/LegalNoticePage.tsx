import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { HOME_PATH } from '../../common/homePath';
import { telAddress } from '../../common/telAddress';
import { BackLink } from '../../ui/Back';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { SiteFooter } from '../../ui/SiteFooter';
import { SIGN_IN_PATH } from '../auth/signInPath';
import styles from './LegalNoticePage.module.css';

/**
 * Who runs the site and who hosts it. Its texts are fixed, supplied with #211: the contact details that
 * the administrators set in the app can be empty, and the law wants them here.
 */
export function LegalNoticePage() {
  const { t } = useTranslation();
  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <CompanyBrand homePath={HOME_PATH} />
      </header>
      <main className={styles.content}>
        <BackLink to={HOME_PATH} />
        <h1 className={styles.title}>{t('legal.title')}</h1>
        <div className={styles.card}>
          <Part title={t('legal.publisher.title')}>
            <p>{t('legal.publisher.identity')}</p>
            <p>{t('legal.publisher.address')}</p>
            <Phone number={t('legal.publisher.phone')} />
            <p>
              {t('legal.email')}{' '}
              <a className={styles.link} href={`mailto:${t('legal.publisher.email')}`}>
                {t('legal.publisher.email')}
              </a>
            </p>
            <p>{t('legal.publisher.siret')}</p>
            <p>{t('legal.publisher.vat')}</p>
          </Part>
          <Part title={t('legal.director.title')}>
            <p>{t('legal.director.name')}</p>
          </Part>
          <Part title={t('legal.host.title')}>
            <p>{t('legal.host.name')}</p>
            <p>{t('legal.host.address')}</p>
            <Phone number={t('legal.host.phone')} />
          </Part>
          <Part title={t('legal.mediator.title')}>
            <p>{t('legal.mediator.missing')}</p>
          </Part>
        </div>
      </main>
      <div className={styles.footer}>
        <SiteFooter adminSignInPath={SIGN_IN_PATH} />
      </div>
    </div>
  );
}

function Part({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className={styles.part}>
      <h2 className={styles.partTitle}>{title}</h2>
      {children}
    </section>
  );
}

function Phone({ number }: { number: string }) {
  const { t } = useTranslation();
  return (
    <p>
      {t('legal.phone')}{' '}
      <a className={styles.link} href={telAddress(number)}>
        {number}
      </a>
    </p>
  );
}
