import type { ReactNode } from 'react';
import { WhileOpen } from './WhileOpen';

/**
 * Shows a page of the public site only once the back end has told that the site is open; while it is closed, everybody
 * goes to the administrators' app, at [appPath]. Every page of the public site goes inside it.
 */
export function RequirePublicSite({ appPath, children }: { appPath: string; children: ReactNode }) {
  return (
    <WhileOpen isOpen={(session) => session.publicSiteOpen} closedPath={appPath}>
      {children}
    </WhileOpen>
  );
}
