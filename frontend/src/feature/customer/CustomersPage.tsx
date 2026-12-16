import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { AppointmentFormDialog } from '../appointment/AppointmentFormDialog';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import { dateAndTime } from '../appointment/appointmentText';
import { useNextAppointments } from '../appointment/useAppointments';
import { LastSyncPill } from '../contacts/LastSyncPill';
import { CustomerDetails } from './CustomerDetails';
import { CustomerFormDialog } from './CustomerFormDialog';
import { customerPath, CUSTOMERS_PATH } from './customerPaths';
import buttons from '../../ui/Button.module.css';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './CustomersPage.module.css';
import { INSERT_TYPES } from './customerForm';
import { Tags } from './Tags';
import { fullName, matchesSearch, sortName } from './customerText';
import { useCustomers, useDeleteCustomer, type Customer } from './useCustomers';

/** The customers: a searchable table, and the details of the one selected (from the address) next to it. */
export function CustomersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { customerId } = useParams();
  const customers = useCustomers();
  const nextAppointments = useNextAppointments();
  const deleteCustomer = useDeleteCustomer();
  const [search, setSearch] = useState('');
  const [deleting, setDeleting] = useState(false);
  // The customer for whom an appointment is being scheduled, from its row or its details.
  const [scheduling, setScheduling] = useState<Customer | null>(null);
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
                  <th scope="col">{t('customers.column.inserts')}</th>
                  <th scope="col">{t('customers.column.nextAppointment')}</th>
                  <th scope="col">
                    <span className={hidden.visuallyHidden}>{t('customers.column.actions')}</span>
                  </th>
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
                      <td>
                        <Tags
                          className={styles.insertTag}
                          labels={INSERT_TYPES.filter((type) => customer.inserts.includes(type)).map((type) =>
                            t(`customers.appliance.insert.${type}`),
                          )}
                        />
                      </td>
                      <td>
                        <NextAppointment next={nextAppointments} customerId={customer.id} />
                      </td>
                      <td className={styles.actions}>
                        <button
                          type="button"
                          className={styles.scheduleButton}
                          aria-label={t('customers.scheduleFor', { name: fullName(customer) })}
                          title={t('customers.schedule')}
                          // The form, not the customer that the row selects.
                          onClick={(event) => {
                            event.stopPropagation();
                            setScheduling(customer);
                          }}
                        >
                          <CalendarIcon />
                        </button>
                      </td>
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
              setScheduling(selected);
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
      {scheduling !== null && (
        <AppointmentFormDialog
          appointment={undefined}
          customer={scheduling}
          onClose={() => {
            setScheduling(null);
          }}
          onSaved={(saved) => {
            setScheduling(null);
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

/** The next appointment of a customer: a link to the agenda on it, "Aucun", or a dash while it is not known. */
function NextAppointment({ next, customerId }: { next: ReturnType<typeof useNextAppointments>; customerId: string }) {
  const { t } = useTranslation();
  if (!next.isSuccess) {
    return t('customers.field.missing');
  }
  const appointment = next.data.get(customerId);
  if (appointment === undefined) {
    return <span className={styles.noAppointment}>{t('appointments.customerDates.none')}</span>;
  }
  return (
    <Link
      to={savedAppointmentPath(appointment)}
      className={styles.appointmentLink}
      // The agenda, not the customer that the row selects.
      onClick={(event) => {
        event.stopPropagation();
      }}
    >
      {dateAndTime(t, new Date(appointment.startsAt))}
    </Link>
  );
}
