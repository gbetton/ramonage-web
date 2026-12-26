import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { customerPath } from '../customer/customerPaths';
import { sortName } from '../customer/customerText';
import { CallbackRequestTable, type ReceivedCallbackRequest } from './CallbackRequestTable';
import { CheckIcon } from './CheckIcon';
import { CreateCustomerDialog } from './CreateCustomerDialog';
import { PutBackIcon } from './PutBackIcon';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './CallbackRequestsPage.module.css';
import { useCallbackRequests, useChangeCallbackRequest } from './useCallbackRequests';

/** The visitors who asked to be called back, those who have waited the longest first, then the handled requests. */
export function CallbackRequestsPage() {
  const { t } = useTranslation();
  const requests = useCallbackRequests();
  const markHandled = useChangeCallbackRequest();
  const putBack = useChangeCallbackRequest();
  const navigate = useNavigate();
  const [toCreate, setToCreate] = useState<ReceivedCallbackRequest | null>(null);
  const [toMark, setToMark] = useState<ReceivedCallbackRequest | null>(null);

  const waiting = requests.data?.filter((request) => request.handledAt === undefined) ?? [];
  const handled = requests.data?.filter((request) => request.handledAt !== undefined) ?? [];

  function closeDialog() {
    setToMark(null);
    markHandled.reset();
  }

  return (
    <>
      <h1 className={pageHeader.title}>
        {t('callbackRequests.title')}
        {waiting.length > 0 && <span className={pageHeader.count}>{waiting.length}</span>}
      </h1>
      <LoadingNotice loading={requests.isPending} />
      {!requests.isPending && (
        <div className={dataTable.card}>
          {requests.isError ? (
            <p role="alert" className={dataTable.loadError}>
              {t('callbackRequests.loadError')}
            </p>
          ) : waiting.length === 0 ? (
            <p className={styles.empty}>
              {t(handled.length === 0 ? 'callbackRequests.empty' : 'callbackRequests.allHandled')}
            </p>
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
            <span className={pageHeader.count}>{handled.length}</span>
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
