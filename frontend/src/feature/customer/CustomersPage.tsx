import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { inFrance } from '../../common/franceTime';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { Pager } from '../../ui/Pager';
import { SearchField } from '../../ui/SearchField';
import { Tags } from '../../ui/Tags';
import { AppointmentFormDialog } from '../appointment/AppointmentFormDialog';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import { dateAndTime } from '../appointment/appointmentText';
import type { AppointmentDate } from '../appointment/useAppointments';
import { CustomerDetails } from './CustomerDetails';
import { CustomerRowsSkeleton } from './CustomerRowsSkeleton';
import { SaveCustomerDialog } from './SaveCustomerDialog';
import { SharedEmailNotice } from './SharedEmailNotice';
import { customerPath, CUSTOMERS_PATH } from './customerPaths';
import buttons from '../../ui/Button.module.css';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import textLink from '../../ui/TextLink.module.css';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './CustomersPage.module.css';
import { INSERT_TYPES } from '../../common/insertTypes';
import { fullName, sortName } from './customerText';
import { useDebouncedValue } from '../../common/useDebouncedValue';
import { usePage } from '../../common/usePage';
import { useCustomer, useCustomerPage, useDeleteCustomer, type Customer } from './useCustomers';

const SEARCH_DELAY_MS = 300;

/**
 * The customers: a searchable table, a page at a time, and the details of the one selected (from the address) next to
 * it, on the page or not.
 */
export function CustomersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { customerId } = useParams();
  const deleteCustomer = useDeleteCustomer();
  const [search, setSearch] = useState('');
  // Searched once the typing pauses, not at every key.
  const searched = useDebouncedValue(search, SEARCH_DELAY_MS);
  const [page, setPage] = usePage(searched);
  // Only the customers who share an e-mail address, from the notice above the list.
  const [sharedOnly, setSharedOnly] = useState(false);
  const customers = useCustomerPage(page, searched, { sharedEmail: sharedOnly });
  const sharedCount = customers.data?.sharedEmailCount ?? 0;
  // Back to the whole list once the last shared address is corrected: set while rendering, like the page above.
  if (sharedOnly && customers.isSuccess && sharedCount === 0) {
    setSharedOnly(false);
    setPage(1);
  }
  const [deleting, setDeleting] = useState(false);
  // The customer for whom an appointment is being scheduled, from its row or its details.
  const [scheduling, setScheduling] = useState<Customer | null>(null);
  // The form shown: { customer: undefined } to add one, null for none.
  const [form, setForm] = useState<{ customer: Customer | undefined } | null>(null);

  const shown = customers.data?.customers ?? [];
  // The next appointments of the customers shown, given with their page; undefined while it loads.
  const nextAppointments =
    customers.data === undefined
      ? undefined
      : new Map(customers.data.nextAppointments.map((next) => [next.customerId, next.appointment]));
  const total = customers.data?.total ?? 0;
  const pages = Math.max(1, Math.ceil(total / (customers.data?.pageSize ?? 1)));
  const onPage = shown.find((customer) => customer.id === customerId);
  // Read on its own only when it is not on the page shown, such as from a link.
  const alone = useCustomer(onPage === undefined ? customerId : undefined);
  const selected = onPage ?? alone.data ?? undefined;
  const searching = searched.trim() !== '';

  // Back to the last page when the one shown no longer exists, such as once its last customer is deleted: set while
  // rendering, as React advises for a state that follows another.
  if (customers.isSuccess && !customers.isPlaceholderData && page > pages) {
    setPage(pages);
  }

  function closeDeleteDialog() {
    setDeleting(false);
    deleteCustomer.reset();
  }

  return (
    <>
      <div className={pageHeader.bar}>
        <h1 className={pageHeader.title}>
          {t('customers.title')}
          {customers.isSuccess && <span className={pageHeader.count}>{total}</span>}
        </h1>
        <div className={pageHeader.tools}>
          {customers.isSuccess && total > 0 && (
            <Pager label={t('customers.pages')} page={page} pages={pages} onChange={setPage} />
          )}
          <SearchField
            label={t('customers.search')}
            placeholder={t('customers.searchPlaceholder')}
            value={search}
            onChange={setSearch}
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
      <LoadingNotice loading={customers.isPending} />
      {sharedCount > 0 && (
        <SharedEmailNotice
          count={sharedCount}
          shown={sharedOnly}
          onToggle={() => {
            setSharedOnly(!sharedOnly);
            setPage(1);
          }}
        />
      )}
      <div className={styles.columns}>
        <div className={`${dataTable.card} ${styles.tableCard}`}>
          {customers.isError ? (
            <p role="alert" className={styles.message}>
              {t('customers.loadError')}
            </p>
          ) : customers.isSuccess && total === 0 && !searching ? (
            <p className={styles.message}>{t('customers.empty')}</p>
          ) : customers.isSuccess && total === 0 ? (
            <p className={styles.message}>{t('customers.noMatch', { search: searched.trim() })}</p>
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
              {customers.isPending && <CustomerRowsSkeleton />}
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
                          tone="ember"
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
            onClose={() => {
              void navigate(CUSTOMERS_PATH);
            }}
          />
        )}
      </div>
      {form !== null && (
        <SaveCustomerDialog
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
function NextAppointment({ next, customerId }: { next: Map<string, AppointmentDate> | undefined; customerId: string }) {
  const { t } = useTranslation();
  if (next === undefined) {
    return t('customers.field.missing');
  }
  const appointment = next.get(customerId);
  if (appointment === undefined) {
    return <span className={styles.noAppointment}>{t('appointments.customerDates.none')}</span>;
  }
  return (
    <Link
      to={savedAppointmentPath(appointment)}
      className={textLink.link}
      // The agenda, not the customer that the row selects.
      onClick={(event) => {
        event.stopPropagation();
      }}
    >
      {dateAndTime(t, inFrance(appointment.startsAt))}
    </Link>
  );
}
