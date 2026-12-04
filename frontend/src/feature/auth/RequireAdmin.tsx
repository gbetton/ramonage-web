import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { useCurrentAdmin } from './useCurrentAdmin';

export const SIGN_IN_PATH = '/connexion';

/** Shows its content to a signed-in administrator only, and sends anybody else to the sign-in screen. */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { data: admin, isPending, isError } = useCurrentAdmin();

  if (isPending) {
    return null;
  }
  if (isError || admin === null) {
    return <Navigate to={SIGN_IN_PATH} replace />;
  }
  return children;
}
