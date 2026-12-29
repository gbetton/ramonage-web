import { useTranslation } from 'react-i18next';
import { Tags } from '../../ui/Tags';
import { SpaceCard, SpaceField, SpaceFields } from './SpaceCard';
import type { SpaceCustomer } from './useSpaceCustomer';

type Installation = Pick<SpaceCustomer, 'inserts' | 'fluePipe' | 'heatingSystems'>;

/** What the customer heats with, in the words of their record; no line for what they do not have. */
export function InstallationCard({ installation }: { installation: Installation }) {
  const { t } = useTranslation();
  const { inserts, fluePipe, heatingSystems } = installation;
  return (
    <SpaceCard title={t('customerSpace.installation')}>
      <SpaceFields>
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
      </SpaceFields>
    </SpaceCard>
  );
}
