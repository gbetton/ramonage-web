import { useTranslation } from 'react-i18next';
import styles from './Activities.module.css';
// Drawn from two photos under the Unsplash License, which allows it without attribution:
// https://unsplash.com/photos/06M6JYNyi30 and https://unsplash.com/photos/Q2IyhjRmtXU
import chimneySweeping from './chimneySweeping.jpg';
import roofCleaning from './roofCleaning.jpg';

const ACTIVITIES = [
  { key: 'chimneySweeping', picture: chimneySweeping },
  { key: 'roofCleaning', picture: roofCleaning },
] as const;

/** What the company does: each activity with its picture and a short text. */
export function Activities() {
  const { t } = useTranslation();

  return (
    <div className={styles.activities}>
      {ACTIVITIES.map(({ key, picture }) => (
        <article key={key} className={styles.activity}>
          <img className={styles.picture} src={picture} alt={t(`company.activities.${key}.picture`)} />
          <h2 className={styles.name}>{t(`company.activities.${key}.name`)}</h2>
          <p className={styles.text}>{t(`company.activities.${key}.text`)}</p>
        </article>
      ))}
    </div>
  );
}
