import skeleton from '../../ui/Skeleton.module.css';
import styles from './RoutePage.module.css';

const STOPS = 6;

/** Gray outlines of the stops and of the map, while the route loads. */
export function RouteSkeleton() {
  return (
    <>
      <div className={styles.side} aria-hidden="true" data-testid="route-loading">
        {Array.from({ length: STOPS }, (_, index) => (
          <div key={index} className={styles.loadingStop}>
            <span className={`${skeleton.bone} ${styles.loadingNumber}`} />
            <span className={styles.loadingText}>
              <span className={skeleton.bone} style={{ width: '45%' }} />
              <span className={skeleton.bone} style={{ width: '80%' }} />
            </span>
          </div>
        ))}
      </div>
      <div className={`${skeleton.bone} ${styles.loadingMap}`} aria-hidden="true" />
    </>
  );
}
