import type { CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './AppointmentsPage.module.css';

interface AppointmentBlockProps {
  /** Its times, only read out: the place of the block in the grid shows them. */
  time: string;
  name: string;
  town: string;
  /** The distance or driving time to the next appointment of the day, when known: shown after the town. */
  travel?: string | undefined;
  /** Whether the block is an hour high or more: its name may then take a second line. */
  tall: boolean;
  selected: boolean;
  /**
   * How it stands out while it is not selected: "near", beside the slot chosen for a request; "asked", a slot asked for,
   * which takes nothing in the agenda.
   */
  look?: 'near' | 'asked' | undefined;
  /** Where the block is in its column. */
  style: CSSProperties;
  /** Selects it; without it, the block is only shown. */
  onClick?: (() => void) | undefined;
}

const LOOKS = { near: styles.nearBlock, asked: styles.askedBlock };

/**
 * An appointment in the agenda: its customer and the town, always in the same text size. The block keeps the height of
 * its time slot; a text too long for it ends with "…", and the details of the appointment show it in full.
 */
export function AppointmentBlock({
  time,
  name,
  town,
  travel,
  tall,
  selected,
  look,
  style,
  onClick,
}: AppointmentBlockProps) {
  const { t } = useTranslation();
  const className = selected ? styles.selectedBlock : look === undefined ? styles.block : LOOKS[look];
  const content = (
    <>
      <span className={hidden.visuallyHidden}>{time}</span>{' '}
      <span className={tall ? styles.tallBlockName : styles.blockName}>{name}</span>{' '}
      <span className={styles.blockPlace}>
        <span className={styles.blockTown}>{town}</span>
        {travel !== undefined && (
          <>
            {' '}
            <span className={styles.blockTravel} aria-hidden="true">
              <span className={styles.blockDot}>·</span>
              {` ${travel} ↓`}
            </span>
            <span className={hidden.visuallyHidden}>{t('appointments.travelToNext', { travel })}</span>
          </>
        )}
      </span>
    </>
  );
  return onClick === undefined ? (
    <div className={className} style={style}>
      {content}
    </div>
  ) : (
    <button type="button" className={className} aria-pressed={selected} style={style} onClick={onClick}>
      {content}
    </button>
  );
}
