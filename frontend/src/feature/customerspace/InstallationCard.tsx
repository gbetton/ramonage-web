import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FluePipeChoice, HeatingSystemChoices, InsertChoices } from '../../ui/ApplianceChoices';
import { Tags } from '../../ui/Tags';
import { EditableCard } from './EditableCard';
import { SpaceField } from './SpaceCard';
import { SpaceForm } from './SpaceForm';
import { useSaveInstallation, type Installation } from './useSaveSpaceCustomer';

/** What the customer heats with, in the words of their record, which they can change; no line for what they do not have. */
export function InstallationCard({ installation }: { installation: Installation }) {
  const { t } = useTranslation();
  const { inserts, fluePipe, heatingSystems } = installation;
  return (
    <EditableCard
      title={t('customerSpace.installation')}
      editLabel={t('customerSpace.editInstallation')}
      fields={
        <>
          {inserts.length > 0 && (
            <SpaceField label={t('customers.field.inserts')}>
              <Tags tone="ember" labels={inserts.map((type) => t(`customers.appliance.insert.${type}`))} />
            </SpaceField>
          )}
          {heatingSystems.length > 0 && (
            <SpaceField label={t('customers.field.heatingSystems')}>
              <Tags
                tone="stone"
                labels={heatingSystems.map((system) => t(`customers.appliance.heatingSystem.${system}`))}
              />
            </SpaceField>
          )}
          <SpaceField label={t('customerSpace.fluePipe')}>
            {fluePipe ? t('customers.appliance.fluePipe.yes') : t('customers.appliance.fluePipe.no')}
          </SpaceField>
        </>
      }
      form={(close) => <InstallationForm initial={{ inserts, fluePipe, heatingSystems }} onClose={close} />}
    />
  );
}

function InstallationForm({ initial, onClose }: { initial: Installation; onClose: () => void }) {
  const [values, setValues] = useState(initial);
  const saving = useSaveInstallation();
  return (
    <SpaceForm
      saving={saving}
      onSubmit={() => {
        saving.mutate(values, { onSuccess: onClose });
      }}
      onCancel={onClose}
    >
      <InsertChoices
        selected={values.inserts}
        onChange={(inserts) => {
          setValues({ ...values, inserts });
        }}
      />
      <HeatingSystemChoices
        selected={values.heatingSystems}
        onChange={(heatingSystems) => {
          setValues({ ...values, heatingSystems });
        }}
      />
      <FluePipeChoice
        present={values.fluePipe}
        onChange={(fluePipe) => {
          setValues({ ...values, fluePipe });
        }}
      />
    </SpaceForm>
  );
}
