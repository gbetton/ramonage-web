import { useTranslation } from 'react-i18next';
import { HEATING_SYSTEMS, type HeatingSystemType } from '../common/heatingSystems';
import { INSERT_TYPES, type InsertType } from '../common/insertTypes';
import { toggled } from '../common/toggled';
import { ChoiceGroup } from './ChoiceGroup';

/** The insert types of a customer: several, or none. */
export function InsertChoices({
  selected,
  hint,
  onChange,
}: {
  selected: readonly InsertType[];
  hint?: string;
  onChange: (inserts: InsertType[]) => void;
}) {
  const { t } = useTranslation();
  return (
    <ChoiceGroup
      legend={t('customers.form.inserts')}
      {...(hint !== undefined && { hint })}
      choices={INSERT_TYPES.map((type) => ({ value: type, label: t(`customers.appliance.insert.${type}`) }))}
      selected={selected}
      onToggle={(type) => {
        onChange(toggled(INSERT_TYPES, selected, type));
      }}
    />
  );
}

/** The heating systems of a customer: several, or none. */
export function HeatingSystemChoices({
  selected,
  onChange,
}: {
  selected: readonly HeatingSystemType[];
  onChange: (heatingSystems: HeatingSystemType[]) => void;
}) {
  const { t } = useTranslation();
  return (
    <ChoiceGroup
      legend={t('customers.form.heatingSystems')}
      choices={HEATING_SYSTEMS.map((system) => ({
        value: system,
        label: t(`customers.appliance.heatingSystem.${system}`),
      }))}
      selected={selected}
      onToggle={(system) => {
        onChange(toggled(HEATING_SYSTEMS, selected, system));
      }}
    />
  );
}

const ANSWERS = ['yes', 'no'] as const;

/** Whether there is a connecting flue pipe: one answer at a time, always given. */
export function FluePipeChoice({ present, onChange }: { present: boolean; onChange: (present: boolean) => void }) {
  const { t } = useTranslation();
  return (
    <ChoiceGroup
      legend={t('customers.form.fluePipe')}
      choices={ANSWERS.map((answer) => ({ value: answer, label: t(`customers.appliance.fluePipe.${answer}`) }))}
      selected={[present ? 'yes' : 'no']}
      onToggle={(answer) => {
        onChange(answer === 'yes');
      }}
    />
  );
}
