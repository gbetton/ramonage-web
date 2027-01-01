import type { ReactNode } from 'react';
import { BackLink } from '../../ui/Back';
import { CompanyPanelLayout } from '../../ui/CompanyPanelLayout';
import { SIGN_IN_PATH } from '../auth/signInPath';

/** What the customer does to sign in, in the same panel as an appointment from the home page; "Retour" goes to [backPath]. */
export function CustomerSignInLayout({ backPath, children }: { backPath: string; children: ReactNode }) {
  return (
    <CompanyPanelLayout adminSignInPath={SIGN_IN_PATH}>
      <BackLink to={backPath} />
      {children}
    </CompanyPanelLayout>
  );
}
