import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import combobox from '../../ui/Combobox.module.css';
import { SuggestionInput, type SuggestionFieldProps } from './SuggestionInput';
import type { SuggestionSource } from './useSuggestions';

type AddressSource = SuggestionSource<components['schemas']['AddressSuggestion']>;

const ADDRESSES: AddressSource = {
  name: 'addresses',
  ask: (q, signal) => apiClient.GET('/addresses', { params: { query: { q } }, signal }),
};

const SPACE_ADDRESSES: AddressSource = {
  name: 'space-addresses',
  ask: (q, signal) => apiClient.GET('/customer-space/addresses', { params: { query: { q } }, signal }),
};

/**
 * A postal address field of the administrators, that suggests French addresses while typing. Any address can still be
 * typed in full.
 */
export function AddressInput(field: SuggestionFieldProps) {
  return <SuggestedAddressInput {...field} source={ADDRESSES} />;
}

/** {@link AddressInput} for a signed-in customer, who cannot call the routes of the administrators. */
export function SpaceAddressInput(field: SuggestionFieldProps) {
  return <SuggestedAddressInput {...field} source={SPACE_ADDRESSES} />;
}

function SuggestedAddressInput(field: SuggestionFieldProps & { source: AddressSource }) {
  const { t } = useTranslation();
  return (
    <SuggestionInput
      {...field}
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
