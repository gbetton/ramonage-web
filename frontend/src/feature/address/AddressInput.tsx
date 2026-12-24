import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import combobox from '../../ui/Combobox.module.css';
import { SuggestionInput, type SuggestionFieldProps } from './SuggestionInput';
import type { SuggestionSource } from './useSuggestions';

const ADDRESSES: SuggestionSource<components['schemas']['AddressSuggestion']> = {
  name: 'addresses',
  ask: (q, signal) => apiClient.GET('/addresses', { params: { query: { q } }, signal }),
};

/** A postal address field that suggests French addresses while typing. Any address can still be typed in full. */
export function AddressInput(field: SuggestionFieldProps) {
  const { t } = useTranslation();
  return (
    <SuggestionInput
      {...field}
      source={ADDRESSES}
      listLabel={t('address.suggestions')}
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
    />
  );
}
