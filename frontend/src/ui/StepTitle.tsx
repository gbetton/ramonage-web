import type { ReactNode } from 'react';
import styles from './StepTitle.module.css';

/**
 * The title of a step that takes the place of another. It gets the focus as it shows, since the button that led there
 * is gone: the keyboard goes on from it, and screen readers read it.
 */
export function StepTitle({ large = false, children }: { large?: boolean; children: ReactNode }) {
  return (
    <h2 ref={focusElement} tabIndex={-1} className={large ? styles.titleLarge : styles.title}>
      {children}
    </h2>
  );
}

/** Kept out of the component, so that it is only called as the title shows. */
function focusElement(element: HTMLElement | null) {
  element?.focus();
}
