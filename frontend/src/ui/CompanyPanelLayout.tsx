import { useCallback, useState, type ReactNode } from 'react';
import { HOME_PATH } from '../common/homePath';
import { Activities } from './Activities';
import { CompanyBrand } from './CompanyBrand';
import { CompanyTitle } from './CompanyTitle';
import styles from './CompanyPanelLayout.module.css';
import { PolicyLinkContext } from './policyLink';
import { SiteFooter } from './SiteFooter';

interface CompanyPanelLayoutProps {
  /** Where the administrators sign in. */
  adminSignInPath: string;
  /** What the visitor or the customer does, in the panel. */
  children: ReactNode;
}

/**
 * The company and what it does on the dark side, as on the home page, and a white panel beside it. The home page and the
 * sign-in of the customers share it, so that going from one to the other only changes the panel. The privacy policy is
 * linked once: at the bottom, unless the panel already tells what the data is for.
 */
export function CompanyPanelLayout({ adminSignInPath, children }: CompanyPanelLayoutProps) {
  const [policyLinked, setPolicyLinked] = useState(false);
  const policyLinkRef = useCallback(() => {
    setPolicyLinked(true);
    return () => {
      setPolicyLinked(false);
    };
  }, []);

  return (
    <main className={styles.page}>
      <div className={styles.presentation}>
        <CompanyBrand homePath={HOME_PATH} />
        <div className={styles.content}>
          <div className={styles.title}>
            <CompanyTitle />
          </div>
          <div className={styles.activities}>
            <Activities />
          </div>
        </div>
      </div>
      <div className={styles.side}>
        <div className={styles.panel}>
          <PolicyLinkContext value={policyLinkRef}>{children}</PolicyLinkContext>
        </div>
        <SiteFooter adminSignInPath={adminSignInPath} inPanel policyLinked={policyLinked} />
      </div>
    </main>
  );
}
