import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { OpeningScreen } from './OpeningScreen';
import { useSession } from './useSession';

type Session = NonNullable<ReturnType<typeof useSession>['data']>;

interface WhileOpenProps {
  /** Whether what the page belongs to is open to the visitors. */
  isOpen: (session: Session) => boolean;
  /** Where everybody goes while it is closed. */
  closedPath: string;
  children: ReactNode;
}

/** Shows a page only once the back end has told that it is open, and leads elsewhere while it is closed. */
export function WhileOpen({ isOpen, closedPath, children }: WhileOpenProps) {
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
  return isOpen(session) ? children : <Navigate to={closedPath} replace />;
}
