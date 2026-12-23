import { BrandScreen, type Brand } from './BrandScreen';
import styles from './LoadingScreen.module.css';
import spinner from './Spinner.module.css';

/** Says, in place of a page, that it is on its way. */
export function LoadingScreen({ brand, text }: { brand: Brand; text: string }) {
  return (
    <BrandScreen brand={brand}>
      <div className={styles.wait}>
        <span className={spinner.onDark} aria-hidden="true" />
        <span role="status">{text}</span>
      </div>
    </BrandScreen>
  );
}
