import { use } from 'react';
import { Trans } from 'react-i18next';
import { Link } from 'react-router';
import { PRIVACY_POLICY_PATH } from '../common/privacyPolicyPath';
import styles from './DataUse.module.css';
import { PolicyLinkContext } from './policyLink';
import textLink from './TextLink.module.css';

/**
 * Above the button of a form, what the data typed is for, as the text [textKey] says it. The privacy policy it links to
 * opens in a new tab, so that what is typed stays.
 */
export function DataUse({ textKey }: { textKey: 'callback.dataUse' | 'customerSignIn.password.dataUse' }) {
  return (
    <p ref={use(PolicyLinkContext)} className={styles.text}>
      <Trans
        i18nKey={textKey}
        components={{ policy: <Link to={PRIVACY_POLICY_PATH} target="_blank" className={textLink.link} /> }}
      />
    </p>
  );
}
