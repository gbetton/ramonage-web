import type { ReactNode } from 'react';
import { WhileOpen } from './WhileOpen';

/**
 * Shows a page of the customer space only once the back end has told that the customer accounts are open; while they are
 * closed, everybody goes to the home page, at [homePath]. Every page of the customer space goes inside it, the sign-in
 * included.
 */
export function RequireCustomerAccount({ homePath, children }: { homePath: string; children: ReactNode }) {
  return (
    <WhileOpen isOpen={(session) => session.customerAccountOpen} closedPath={homePath}>
      {children}
    </WhileOpen>
  );
}
