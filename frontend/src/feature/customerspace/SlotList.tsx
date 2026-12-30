import { useRef } from 'react';
import { useTranslation } from 'react-i18next';
import type { components } from '../../api/schema';
import styles from './SlotList.module.css';
import { slotText } from './visitText';

export type SpaceSlot = components['schemas']['SpaceSlot'];

interface SlotListProps {
  /** In order of preference. */
  slots: readonly SpaceSlot[];
  /** Adds a button to remove each slot. */
  onRemove?: (slot: SpaceSlot) => void;
}

/** The slots of a request, numbered in order of preference; one alone has no number. */
export function SlotList({ slots, onRemove }: SlotListProps) {
  const { t } = useTranslation();
  const list = useRef<HTMLOListElement>(null);
  return (
    // The number of each slot is written, as the style of the list hides those of the browser.
    <ol ref={list} className={styles.slots} tabIndex={-1}>
      {slots.map((slot, index) => {
        const text = slotText(t, slot);
        return (
          <li key={slot.startsAt} className={styles.slot}>
            {slots.length > 1 && <span className={styles.rank}>{index + 1}</span>}
            <span className={styles.text}>{text}</span>
            {onRemove !== undefined && (
              <button
                type="button"
                className={styles.remove}
                aria-label={t('customerSpace.request.removeSlot', { slot: text })}
                onClick={() => {
                  // The button goes with its slot: the focus stays in the list.
                  list.current?.focus();
                  onRemove(slot);
                }}
              >
                <CrossIcon />
              </button>
            )}
          </li>
        );
      })}
    </ol>
  );
}

function CrossIcon() {
  return (
    <svg
      width="18"
      height="18"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      aria-hidden="true"
    >
      <path d="M6 6l12 12M18 6L6 18" />
    </svg>
  );
}
