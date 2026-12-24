import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { OpeningScreen } from './OpeningScreen';
import { SIGN_IN_PATH } from './signInPath';
import { useCurrentAdmin } from './useCurrentAdmin';

/**
 * Shows its content to a signed-in administrator only, and sends anybody else to the sign-in screen, once the back end
 * has told which: a server that cannot be reached says nothing about who is signed in.
 */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { data: admin, isError, refetch } = useCurrentAdmin();

  // Without any answer yet: an error later on leaves the last answer, and the page, as they are.
  if (admin === undefined) {
    return (
      <OpeningScreen
        brand="app.title"
        failed={isError}
        onRetry={() => {
          void refetch();
        }}
      />
    );
  }
  if (admin === null) {
    return <Navigate to={SIGN_IN_PATH} replace />;
  }
  return children;
}
