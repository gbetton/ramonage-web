import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useDebouncedValue } from '../../common/useDebouncedValue';
import { usePage } from '../../common/usePage';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { Pager } from '../../ui/Pager';
import { SearchField } from '../../ui/SearchField';
import { customerPath } from '../customer/customerPaths';
import { sortName } from '../customer/customerText';
import { CallbackRequestTable } from './CallbackRequestTable';
import { CheckIcon } from './CheckIcon';
import { CreateCustomerDialog } from './CreateCustomerDialog';
import { PutBackIcon } from './PutBackIcon';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './CallbackRequestsPage.module.css';
import {
  isToHandle,
  useCallbackRequestPage,
  useChangeCallbackRequest,
  type ReceivedCallbackRequest,
} from './useCallbackRequests';

const SEARCH_DELAY_MS = 300;

/**
 * The visitors who asked to be called back, those who have waited the longest first, then the handled requests:
 * searchable, a page at a time, on which the first handled requests can follow the last ones to handle.
 */
export function CallbackRequestsPage() {
  const { t } = useTranslation();
  const [search, setSearch] = useState('');
  // Searched once the typing pauses, not at every key.
  const searched = useDebouncedValue(search, SEARCH_DELAY_MS);
  const [page, setPage] = usePage(searched);
  const requests = useCallbackRequestPage(page, searched);
  const markHandled = useChangeCallbackRequest();
  const putBack = useChangeCallbackRequest();
  const navigate = useNavigate();
  const [toCreate, setToCreate] = useState<ReceivedCallbackRequest | null>(null);
  const [toMark, setToMark] = useState<ReceivedCallbackRequest | null>(null);

  const shown = requests.data?.requests ?? [];
  const waiting = shown.filter(isToHandle);
  const handled = shown.filter((request) => !isToHandle(request));
  const total = requests.data?.total ?? 0;
  const toHandle = requests.data?.toHandle ?? 0;
  const pages = Math.max(1, Math.ceil(total / (requests.data?.pageSize ?? 1)));

  // Back to the last page when the one shown no longer exists, such as once a request is deleted: set while rendering,
  // as React advises for a state that follows another.
  if (requests.isSuccess && !requests.isPlaceholderData && page > pages) {
    setPage(pages);
  }

  /** Says that there is no request to handle, or none at all. */
  function noneToHandle() {
    const wanted = searched.trim();
    if (wanted === '') {
      return t(total === 0 ? 'callbackRequests.empty' : 'callbackRequests.allHandled');
    }
    return t(total === 0 ? 'callbackRequests.noMatch' : 'callbackRequests.noMatchToHandle', { search: wanted });
  }

  function closeDialog() {
    setToMark(null);
    markHandled.reset();
  }

  return (
    <>
      <div className={pageHeader.bar}>
        <h1 className={pageHeader.title}>
          {t('callbackRequests.title')}
          {toHandle > 0 && <span className={pageHeader.count}>{toHandle}</span>}
        </h1>
        <div className={pageHeader.tools}>
          {requests.isSuccess && total > 0 && (
            <Pager label={t('callbackRequests.pages')} page={page} pages={pages} onChange={setPage} />
          )}
          <SearchField
            wide
            label={t('callbackRequests.search')}
            placeholder={t('callbackRequests.searchPlaceholder')}
            value={search}
            onChange={setSearch}
          />
        </div>
      </div>
      <LoadingNotice loading={requests.isPending} />
      {/* Nothing here on the pages after the last request to handle. */}
      {!requests.isPending && (requests.isError || toHandle === 0 || waiting.length > 0) && (
        <div className={dataTable.card}>
          {requests.isError ? (
            <p role="alert" className={dataTable.loadError}>
              {t('callbackRequests.loadError')}
            </p>
          ) : toHandle === 0 ? (
            <p className={styles.empty}>{noneToHandle()}</p>
          ) : (
            <CallbackRequestTable
              requests={waiting}
              onCreateCustomer={setToCreate}
              action={(request) => {
                const label = t('callbackRequests.markHandled', { name: sortName(request) });
                return (
                  <button
                    type="button"
                    className={styles.check}
                    aria-label={label}
                    title={label}
                    onClick={() => {
                      setToMark(request);
                    }}
                  >
                    <CheckIcon />
                  </button>
                );
              }}
            />
          )}
        </div>
      )}
      {!requests.isError && handled.length > 0 && (
        <>
          <h2 className={styles.handledTitle}>
            {t('callbackRequests.handledTitle')}
            <span className={pageHeader.count}>{total - toHandle}</span>
          </h2>
          {putBack.isError && (
            <p role="alert" className={styles.putBackError}>
              {t('callbackRequests.putBackError')}
            </p>
          )}
          <div className={dataTable.card}>
            <CallbackRequestTable
              handled
              requests={handled}
              onCreateCustomer={setToCreate}
              action={(request) => {
                const label = t('callbackRequests.putBack', { name: sortName(request) });
                return (
                  <button
                    type="button"
                    className={styles.putBack}
                    aria-label={label}
                    title={label}
                    disabled={putBack.isPending}
                    onClick={() => {
                      putBack.mutate({ id: request.id, handled: false });
                    }}
                  >
                    <PutBackIcon />
                  </button>
                );
              }}
            />
          </div>
        </>
      )}
      {toCreate !== null && (
        <CreateCustomerDialog
          request={toCreate}
          onClose={() => {
            setToCreate(null);
          }}
          onCreated={(customer) => {
            setToCreate(null);
            void navigate(customerPath(customer.id));
          }}
        />
      )}
      <ConfirmDialog
        open={toMark !== null}
        title={t('callbackRequests.handleDialog.title')}
        confirmLabel={t('callbackRequests.handleDialog.confirm')}
        destructive={false}
        pending={markHandled.isPending}
        error={markHandled.isError ? t('callbackRequests.handleDialog.error') : null}
        onCancel={closeDialog}
        onConfirm={() => {
          if (toMark !== null) {
            markHandled.mutate({ id: toMark.id, handled: true }, { onSuccess: closeDialog });
          }
        }}
      >
        {toMark !== null && t('callbackRequests.handleDialog.text', { name: sortName(toMark) })}
      </ConfirmDialog>
    </>
  );
}
