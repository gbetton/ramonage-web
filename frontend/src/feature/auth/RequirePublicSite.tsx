import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { OpeningScreen } from './OpeningScreen';
import { useSession } from './useSession';

/**
 * Shows a page of the public site only once the back end has told that the site is open; while it is closed, everybody
 * goes to the administrators' app, at [appPath]. Every page of the public site goes inside it.
 */
export function RequirePublicSite({ appPath, children }: { appPath: string; children: ReactNode }) {
  const { data: session, isError, refetch } = useSession();

  // Without any answer yet: an error later on leaves the last answer, and the page, as they are.
  if (session === undefined) {
    return (
      <OpeningScreen
        brand="company.name"
        failed={isError}
        onRetry={() => {
          void refetch();
        }}
      />
    );
  }
  if (!session.publicSiteOpen) {
    return <Navigate to={appPath} replace />;
  }
  return children;
}
