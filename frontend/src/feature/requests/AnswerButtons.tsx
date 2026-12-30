import { useTranslation } from 'react-i18next';
import { fullName } from '../customer/customerText';
import buttons from '../../ui/Button.module.css';
import type { useAnswerRequest } from './useAnswerRequest';
import type { WaitingAppointmentRequest } from './useAppointmentRequests';

interface AnswerButtonsProps {
  request: WaitingAppointmentRequest;
  /** The place of the slot chosen, from 0, or -1 when none is free: it cannot be accepted then. */
  chosen: number;
  answer: ReturnType<typeof useAnswerRequest>;
}

/** Accepts the slot chosen of a request, or refuses the request: at once, without a confirmation, as chosen by the user. */
export function AnswerButtons({ request, chosen, answer }: AnswerButtonsProps) {
  const { t } = useTranslation();
  const slot = request.slots[chosen];
  const name = fullName(request.customer);
  return (
    <>
      <button
        type="button"
        className={buttons.primary}
        aria-label={t('appointmentRequests.acceptOf', { name })}
        disabled={slot === undefined || answer.isPending}
        onClick={() => {
          if (slot !== undefined) {
            answer.mutate({ request, startsAt: slot.startsAt });
          }
        }}
      >
        {t('appointmentRequests.accept')}
      </button>
      <button
        type="button"
        className={buttons.dangerOutline}
        aria-label={t('appointmentRequests.refuseOf', { name })}
        disabled={answer.isPending}
        onClick={() => {
          answer.mutate({ request });
        }}
      >
        {t('appointmentRequests.refuse')}
      </button>
    </>
  );
}
