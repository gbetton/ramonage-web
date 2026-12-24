import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import combobox from '../../ui/Combobox.module.css';
import { SuggestionInput, type SuggestionFieldProps } from './SuggestionInput';
import type { SuggestionSource } from './useSuggestions';

const TOWNS: SuggestionSource<components['schemas']['TownSuggestion']> = {
  name: 'towns',
  ask: (q, signal) => apiClient.GET('/towns', { params: { query: { q } }, signal }),
};

/** A field that suggests French towns while typing, open to visitors. Any town can still be typed in full. */
export function TownInput(field: SuggestionFieldProps) {
  const { t } = useTranslation();
  return (
    <SuggestionInput
      {...field}
      source={TOWNS}
      listLabel={t('address.townSuggestions')}
      renderOption={({ name, department }) => (
        <>
          <strong>{name}</strong> {department !== undefined && <span className={combobox.place}>({department})</span>}
        </>
      )}
    />
  );
}
