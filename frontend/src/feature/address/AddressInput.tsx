import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Combobox } from '../../ui/Combobox';
import combobox from '../../ui/Combobox.module.css';
import { useAddressSuggestions } from './useAddressSuggestions';

interface AddressInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  maxLength: number;
  invalid: boolean;
  /** The id of the error message under the field, when there is one. */
  describedBy: string | undefined;
}

/** A postal address field that suggests French addresses while typing. Any address can still be typed in full. */
export function AddressInput({ id, value, onChange, maxLength, invalid, describedBy }: AddressInputProps) {
  const { t } = useTranslation();
  // Suggestions are only asked while the address is being typed, not for an address already picked or loaded.
  const [typing, setTyping] = useState(false);
  const suggestions = useAddressSuggestions(value, typing);

  return (
    <Combobox
      id={id}
      value={value}
      maxLength={maxLength}
      invalid={invalid}
      describedBy={describedBy}
      options={typing ? (suggestions.data ?? []) : []}
      optionKey={(suggestion) => suggestion.label}
      renderOption={(suggestion) =>
        suggestion.street !== undefined && suggestion.city !== undefined ? (
          <>
            <strong>{suggestion.street}</strong>{' '}
            <span className={combobox.place}>
              {[suggestion.postcode, suggestion.city].filter((part) => part !== undefined).join(' ')}
            </span>
          </>
        ) : (
          suggestion.label
        )
      }
      listLabel={t('address.suggestions')}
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
