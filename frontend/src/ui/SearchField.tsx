import styles from './SearchField.module.css';

interface SearchFieldProps {
  /** What is searched, for screen readers. */
  label: string;
  /** What can be typed. */
  placeholder: string;
  value: string;
  onChange: (value: string) => void;
}

/** The field that searches the list of a page, beside its title. */
export function SearchField({ label, placeholder, value, onChange }: SearchFieldProps) {
  return (
    <input
      type="search"
      className={styles.search}
      value={value}
      aria-label={label}
      placeholder={placeholder}
      onChange={(event) => {
        onChange(event.target.value);
      }}
    />
  );
}
