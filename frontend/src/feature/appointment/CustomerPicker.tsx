import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useDebouncedValue } from '../../common/useDebouncedValue';
import { Combobox } from '../../ui/Combobox';
import combobox from '../../ui/Combobox.module.css';
import { sortName } from '../customer/customerText';
import { useCustomerPage, type Customer } from '../customer/useCustomers';

interface CustomerPickerProps {
  id: string;
  /** The text of the field. */
  value: string;
  /** Called with the text typed: no customer is chosen any more. */
  onType: (text: string) => void;
  onPick: (customer: Customer) => void;
  invalid: boolean;
  describedBy: string | undefined;
}

/** The back end is asked once the typing pauses, not at every key. */
const SEARCH_DELAY_MS = 300;

/**
 * A field that suggests the first customers, ten at most, whose name, phone, e-mail or address contains the text typed,
 * and tells how many match.
 */
export function CustomerPicker({ id, value, onType, onPick, invalid, describedBy }: CustomerPickerProps) {
  const { t } = useTranslation();
  const [typing, setTyping] = useState(false);
  const searched = useDebouncedValue(value.trim(), SEARCH_DELAY_MS);
  const searching = typing && value.trim() !== '' && searched !== '';
  const found = useCustomerPage(1, searched, { enabled: searching });
  // Only the answer to the text shown: none while the typing goes on, nor the previous search kept while loading.
  const answer = searched === value.trim() && !found.isPlaceholderData ? found.data : undefined;
  const options = searching ? (answer?.customers ?? []) : [];

  return (
    <Combobox
      id={id}
      value={value}
      placeholder={t('appointments.form.customerPlaceholder')}
      invalid={invalid}
      describedBy={describedBy}
      options={options}
      optionKey={(customer) => customer.id}
      renderOption={(customer) => (
        <>
          <strong>{sortName(customer)}</strong> <span className={combobox.place}>{customer.address}</span>
        </>
      )}
      listLabel={t('appointments.form.customerSuggestions')}
      badge={
        searching && answer !== undefined ? t('appointments.form.customerCount', { count: answer.total }) : undefined
      }
      onInput={(text) => {
        onType(text);
        setTyping(true);
      }}
      onPick={(customer) => {
        onPick(customer);
        setTyping(false);
      }}
      onDismiss={() => {
        setTyping(false);
      }}
    />
  );
}
