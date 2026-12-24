import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Combobox } from '../../ui/Combobox';
import combobox from '../../ui/Combobox.module.css';
import { useSuggestions, type SuggestionSource } from './useSuggestions';

/** What the forms give to a field with suggestions. */
export interface SuggestionFieldProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  maxLength: number;
  invalid: boolean;
  /** The id of the error message under the field, when there is one. */
  describedBy: string | undefined;
}

interface SuggestionInputProps<T> extends SuggestionFieldProps {
  source: SuggestionSource<T>;
  renderOption: (suggestion: T) => ReactNode;
  /** The accessible name of the list of suggestions. */
  listLabel: string;
}

/**
 * A text field that suggests places of the Base Adresse Nationale while typing: picking one writes its label. Any
 * text can still be typed in full.
 */
export function SuggestionInput<T extends { label: string }>({
  source,
  value,
  onChange,
  ...field
}: SuggestionInputProps<T>) {
  const { t } = useTranslation();
  // Suggestions are only asked while the text is being typed, not for one already picked or loaded.
  const [typing, setTyping] = useState(false);
  const suggestions = useSuggestions(source, value, typing);

  return (
    <Combobox
      {...field}
      value={value}
      options={typing ? (suggestions.data ?? []) : []}
      optionKey={(suggestion) => suggestion.label}
      footer={<span className={combobox.source}>{t('address.source')}</span>}
      onInput={(text) => {
        onChange(text);
        setTyping(true);
      }}
      onPick={(suggestion) => {
        onChange(suggestion.label);
        setTyping(false);
      }}
      onDismiss={() => {
        setTyping(false);
      }}
    />
  );
}
