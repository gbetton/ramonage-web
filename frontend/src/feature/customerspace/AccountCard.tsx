import { useTranslation } from 'react-i18next';
import { DownloadIcon } from '../../ui/DownloadIcon';
import formCard from '../../ui/FormCard.module.css';
import styles from './AccountCard.module.css';
import { ContactDetailsForm } from './ContactDetailsForm';
import { DeleteAccount } from './DeleteAccount';
import { EditableCard } from './EditableCard';
import { SpaceField } from './SpaceCard';
import { useDownloadPersonalData } from './useDownloadPersonalData';
import type { SpaceCustomer } from './useSpaceCustomer';

/**
 * How to reach the customer and where to go, which they can change, then what they can do with their account. The email
 * address is only shown: they sign in with it.
 */
export function AccountCard({ customer }: { customer: SpaceCustomer }) {
  const { t } = useTranslation();
  const download = useDownloadPersonalData();
  const { phone, email, address, nextAppointment } = customer;
  return (
    <EditableCard
      title={t('customerSpace.account.title')}
      editLabel={t('customerSpace.editContactDetails')}
      fields={
        <>
          <SpaceField label={t('customers.field.phone')}>{phone}</SpaceField>
          {email !== undefined && <SpaceField label={t('customers.field.email')}>{email}</SpaceField>}
          <SpaceField label={t('customers.field.address')}>{address}</SpaceField>
        </>
      }
      footer={
        <>
          {download.isError && (
            <p role="alert" className={formCard.error}>
              {t('customerSpace.personalData.error')}
            </p>
          )}
          <div className={styles.actions}>
            <button
              type="button"
              className={styles.download}
              disabled={download.isPending}
              onClick={() => {
                download.mutate();
              }}
            >
              <DownloadIcon />
              {t('customerSpace.personalData.download')}
            </button>
            <DeleteAccount nextAppointment={nextAppointment} />
          </div>
        </>
      }
      form={(close) => (
        <ContactDetailsForm initial={{ phone, address }} nextAppointment={nextAppointment} onClose={close} />
      )}
    />
  );
}
