import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import fieldList from '../../ui/FieldList.module.css';
import { StepTitle } from '../../ui/StepTitle';
import { SuccessIcon } from '../../ui/SuccessIcon';
import { FIELD_ORDER, type CallbackRequest } from './callbackRequest';
import styles from './CallbackForm.module.css';

/** Names as one sentence: only the first one keeps its capital. */
function sentence(names: string[]): string {
  return names.map((name, index) => (index === 0 ? name : name.toLowerCase())).join(', ');
}

/** Confirms a callback request, with what was sent, so that a mistake in the number is noticed. */
export function CallbackSent({ request, onClose }: { request: CallbackRequest; onClose: () => void }) {
  const { t } = useTranslation();
  const answers = {
    ...request,
    services: sentence(request.services.map((kind) => t(`callback.service.${kind}.name`))),
    inserts: sentence(request.inserts.map((type) => t(`customers.appliance.insert.${type}`))),
  };
  return (
    <div className={styles.sent}>
      <SuccessIcon />
      <StepTitle>{t('callback.sent.title')}</StepTitle>
      <p className={styles.text}>{t('callback.sent.text')}</p>
      <div className={styles.summary}>
        <dl className={`${fieldList.fields} ${styles.answers}`}>
          {FIELD_ORDER.filter((name) => answers[name] !== '').map((name) => (
            <div key={name}>
              <dt>{t(`callback.${name}`)}</dt>
              <dd>{answers[name]}</dd>
            </div>
          ))}
        </dl>
      </div>
      <button type="button" className={buttons.secondary} onClick={onClose}>
        {t('callback.sent.close')}
      </button>
    </div>
  );
}
