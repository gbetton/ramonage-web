import styles from './SearchField.module.css';

interface SearchFieldProps {
  /** What is searched, for screen readers. */
  label: string;
  /** What can be typed. */
  placeholder: string;
  /** For a longer placeholder. */
  wide?: boolean;
  value: string;
  onChange: (value: string) => void;
}

/** The field that searches the list of a page, beside its title. */
export function SearchField({ label, placeholder, wide = false, value, onChange }: SearchFieldProps) {
  return (
    <input
      type="search"
      className={wide ? styles.wideSearch : styles.search}
      value={value}
      aria-label={label}
      placeholder={placeholder}
      onChange={(event) => {
        onChange(event.target.value);
      }}
    />
  );
}
