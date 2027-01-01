import type { ReactNode } from 'react';
import { HOME_PATH } from '../../common/homePath';
import { BackLink } from '../../ui/Back';
import { CompanyBrand } from '../../ui/CompanyBrand';
import { SiteFooter } from '../../ui/SiteFooter';
import { SIGN_IN_PATH } from '../auth/signInPath';
import styles from './LegalPage.module.css';

interface LegalPageProps {
  title: string;
  /** Under the title, such as the date of the text. */
  subtitle?: string;
  children: ReactNode;
}

/** The frame of the legal texts: the company, the way back to the home page, the title and the footer. */
export function LegalPage({ title, subtitle, children }: LegalPageProps) {
  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <CompanyBrand homePath={HOME_PATH} />
      </header>
      <main className={styles.content}>
        <BackLink to={HOME_PATH} />
        <div className={styles.heading}>
          <h1 className={styles.title}>{title}</h1>
          {subtitle !== undefined && <p className={styles.subtitle}>{subtitle}</p>}
        </div>
        {children}
      </main>
      <div className={styles.footer}>
        <SiteFooter adminSignInPath={SIGN_IN_PATH} />
      </div>
    </div>
  );
}
