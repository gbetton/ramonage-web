import { useLayoutEffect, useRef, type CSSProperties } from 'react';
import { useTranslation } from 'react-i18next';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './AppointmentsPage.module.css';

interface AppointmentBlockProps {
  time: string;
  name: string;
  town: string;
  /** The distance or driving time to the next appointment of the day, when known: shown after the town. */
  travel?: string | undefined;
  selected: boolean;
  /** Where the block is in its column. */
  style: CSSProperties;
  onClick: () => void;
}

/** The smallest text, as a share of the usual size, and the step to reach it. */
const MIN_SCALE = 0.55;
const STEP = 0.05;

/**
 * An appointment in the agenda: its times, its customer and the town, never cut. The block keeps the height of its
 * time slot; its text gets smaller until everything fits, first on three lines, then on lines that run on.
 */
export function AppointmentBlock({ time, name, town, travel, selected, style, onClick }: AppointmentBlockProps) {
  const { t } = useTranslation();
  const block = useRef<HTMLButtonElement>(null);

  useLayoutEffect(() => {
    const element = block.current;
    if (element === null) {
      return;
    }
    const target = element;
    function fit() {
      for (const runOn of [false, true]) {
        target.dataset.runOn = String(runOn);
        for (let scale = 1; scale >= MIN_SCALE - STEP / 2; scale -= STEP) {
          target.style.setProperty('--scale', scale.toFixed(2));
          if (target.scrollHeight <= target.clientHeight && target.scrollWidth <= target.clientWidth) {
            return;
          }
        }
      }
    }
    fit();
    // The text gets wider once the fonts of the app are loaded: fit again then. jsdom, in the tests, has no fonts
    // and no layout to observe.
    const fonts = 'fonts' in document ? document.fonts : undefined;
    fonts?.addEventListener('loadingdone', fit);
    // Fits again when the column gets narrower or wider.
    const observer = typeof ResizeObserver === 'undefined' ? undefined : new ResizeObserver(fit);
    observer?.observe(target);
    return () => {
      fonts?.removeEventListener('loadingdone', fit);
      observer?.disconnect();
    };
  }, [time, name, town, travel]);

  return (
    <button
      ref={block}
      type="button"
      className={selected ? styles.selectedBlock : styles.block}
      aria-pressed={selected}
      style={style}
      onClick={onClick}
    >
      <span className={styles.blockTime}>{time}</span>
      <span className={styles.separator} aria-hidden="true">
        {' · '}
      </span>
      <span className={styles.blockName}>{name}</span>
      <span className={styles.separator} aria-hidden="true">
        {' · '}
      </span>
      <span className={styles.blockTown}>
        {town}
        {travel !== undefined && (
          <>
            {/* The line may break before the road, never within it. */}{' '}
            <span className={styles.blockTravel} aria-hidden="true">
              {`· ${travel} ↓`}
            </span>
            <span className={hidden.visuallyHidden}>{t('appointments.travelToNext', { travel })}</span>
          </>
        )}
      </span>
    </button>
  );
}
