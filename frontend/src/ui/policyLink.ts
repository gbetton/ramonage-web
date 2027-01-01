import { createContext, type RefCallback } from 'react';

/**
 * Put as the ref of what links to the privacy policy in the white panel: as long as it shows, the links at the bottom of
 * the panel leave the policy out. Undefined outside the panel.
 */
export const PolicyLinkContext = createContext<RefCallback<HTMLElement> | undefined>(undefined);
