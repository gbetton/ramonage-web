import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Combobox } from '../../ui/Combobox';
import combobox from '../../ui/Combobox.module.css';
import { matchesSearch, sortName } from '../customer/customerText';
import { useCustomers, type Customer } from '../customer/useCustomers';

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

/** At most this many customers are suggested. */
const MAX_SUGGESTIONS = 8;

/** A field that suggests the customers whose name, phone, e-mail or address contains the text typed. */
export function CustomerPicker({ id, value, onType, onPick, invalid, describedBy }: CustomerPickerProps) {
  const { t } = useTranslation();
  const customers = useCustomers();
  const [typing, setTyping] = useState(false);
  const options =
    typing && value.trim() !== ''
      ? (customers.data ?? []).filter((customer) => matchesSearch(customer, value)).slice(0, MAX_SUGGESTIONS)
      : [];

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
