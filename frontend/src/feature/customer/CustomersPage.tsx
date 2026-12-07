import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { AppointmentFormDialog } from '../appointment/AppointmentFormDialog';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import { LastSyncPill } from '../contacts/LastSyncPill';
import { CustomerDetails } from './CustomerDetails';
import { CustomerFormDialog } from './CustomerFormDialog';
import { customerPath, CUSTOMERS_PATH } from './customerPaths';
import buttons from '../../ui/Button.module.css';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './CustomersPage.module.css';
import { fullName, matchesSearch, sortName } from './customerText';
import { useCustomers, useDeleteCustomer, type Customer } from './useCustomers';

/** The customers: a searchable table, and the details of the one selected (from the address) next to it. */
export function CustomersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { customerId } = useParams();
  const customers = useCustomers();
  const deleteCustomer = useDeleteCustomer();
  const [search, setSearch] = useState('');
  const [deleting, setDeleting] = useState(false);
  const [scheduling, setScheduling] = useState(false);
  // The form shown: { customer: undefined } to add one, null for none.
  const [form, setForm] = useState<{ customer: Customer | undefined } | null>(null);

  const all = customers.data ?? [];
  const shown = all.filter((customer) => matchesSearch(customer, search));
  const selected = all.find((customer) => customer.id === customerId);

  function closeDeleteDialog() {
    setDeleting(false);
    deleteCustomer.reset();
  }

  return (
    <>
      <div className={styles.header}>
        <h1 className={pageHeader.title}>
          {t('customers.title')}
          {customers.isSuccess && <span className={pageHeader.count}>{all.length}</span>}
        </h1>
        <div className={styles.tools}>
          <LastSyncPill />
          <input
            type="search"
            className={styles.search}
            value={search}
            aria-label={t('customers.search')}
            placeholder={t('customers.searchPlaceholder')}
            onChange={(event) => {
              setSearch(event.target.value);
            }}
          />
          <button
            type="button"
            className={buttons.primary}
            onClick={() => {
              setForm({ customer: undefined });
            }}
          >
            {t('customers.new')}
          </button>
        </div>
      </div>
      <div className={styles.columns}>
        <div className={`${dataTable.card} ${styles.tableCard}`}>
          {customers.isError ? (
            <p role="alert" className={styles.message}>
              {t('customers.loadError')}
            </p>
          ) : customers.isSuccess && all.length === 0 ? (
            <p className={styles.message}>{t('customers.empty')}</p>
          ) : customers.isSuccess && shown.length === 0 ? (
            <p className={styles.message}>{t('customers.noMatch', { search: search.trim() })}</p>
          ) : (
            <table className={dataTable.table}>
              <thead>
                <tr>
                  <th scope="col">{t('customers.column.name')}</th>
                  <th scope="col">{t('customers.column.phone')}</th>
                  <th scope="col">{t('customers.column.address')}</th>
                </tr>
              </thead>
              <tbody>
                {shown.map((customer) => {
                  const isSelected = customer.id === customerId;
                  return (
                    <tr
                      key={customer.id}
                      className={isSelected ? styles.selectedRow : styles.row}
                      // The whole row selects the customer; the link in the name does it for the keyboard.
                      onClick={() => {
                        void navigate(customerPath(customer.id));
                      }}
                    >
                      <td className={styles.name}>
                        <Link
                          to={customerPath(customer.id)}
                          className={styles.nameLink}
                          aria-current={isSelected ? 'page' : undefined}
                        >
                          {sortName(customer)}
                        </Link>
                      </td>
                      <td className={styles.phone}>{customer.phone}</td>
                      <td>{customer.address}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
        {selected !== undefined && (
          <CustomerDetails
            customer={selected}
            onSchedule={() => {
              setScheduling(true);
            }}
            onEdit={() => {
              setForm({ customer: selected });
            }}
            onDelete={() => {
              setDeleting(true);
            }}
          />
        )}
      </div>
      {form !== null && (
        <CustomerFormDialog
          customer={form.customer}
          onClose={() => {
            setForm(null);
          }}
          onSaved={(saved) => {
            setForm(null);
            void navigate(customerPath(saved.id));
          }}
        />
      )}
      {scheduling && selected !== undefined && (
        <AppointmentFormDialog
          appointment={undefined}
          customer={selected}
          onClose={() => {
            setScheduling(false);
          }}
          onSaved={(saved) => {
            setScheduling(false);
            void navigate(savedAppointmentPath(saved));
          }}
        />
      )}
      <ConfirmDialog
        open={deleting && selected !== undefined}
        title={t('customers.deleteDialog.title')}
        confirmLabel={t('customers.delete')}
        pending={deleteCustomer.isPending}
        error={deleteCustomer.isError ? t('customers.deleteDialog.error') : null}
        onCancel={closeDeleteDialog}
        onConfirm={() => {
          if (selected !== undefined) {
            deleteCustomer.mutate(selected.id, {
              onSuccess: () => {
                closeDeleteDialog();
                void navigate(CUSTOMERS_PATH);
              },
            });
          }
        }}
      >
        {selected !== undefined && t('customers.deleteDialog.text', { name: fullName(selected) })}
      </ConfirmDialog>
    </>
  );
}
