import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { PencilIcon } from '../../ui/PencilIcon';
import { SpaceCard, SpaceFields } from './SpaceCard';
import styles from './SpaceCard.module.css';

interface EditableCardProps {
  title: string;
  /** What the button to change the card says to a screen reader: which card it changes. */
  editLabel: string;
  /** The card as it is read: its `SpaceField`s. */
  fields: ReactNode;
  /** Under the fields, while the card is read. */
  footer?: ReactNode;
  /** The form that takes their place: it calls [close] once it has saved, or to give up. */
  form: (close: () => void) => ReactNode;
}

/** A card of the customer's record that turns into a form in place, with its button "Modifier". */
export function EditableCard({ title, editLabel, fields, footer, form }: EditableCardProps) {
  const { t } = useTranslation();
  const [state, setState] = useState<'read' | 'editing' | 'closed'>('read');
  if (state === 'editing') {
    return (
      <SpaceCard title={title}>
        {form(() => {
          setState('closed');
        })}
      </SpaceCard>
    );
  }
  return (
    <SpaceCard
      title={title}
      action={
        <button
          type="button"
          className={styles.edit}
          aria-label={editLabel}
          // The focus comes back here from the form, which is gone.
          autoFocus={state === 'closed'}
          onClick={() => {
            setState('editing');
          }}
        >
          <PencilIcon />
          {t('customerSpace.edit')}
        </button>
      }
    >
      <SpaceFields>{fields}</SpaceFields>
      {footer}
    </SpaceCard>
  );
}
