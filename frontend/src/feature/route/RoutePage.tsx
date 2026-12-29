import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router';
import { inFrance } from '../../common/franceTime';
import pageHeader from '../../ui/PageHeader.module.css';
import { ADMINS_PATH } from '../admin/adminPaths';
import { appointmentsPath } from '../appointment/appointmentPaths';
import { dayTitle, timeText } from '../../common/dateText';
import { townOf, travelTimeText } from '../appointment/appointmentText';
import { addDays, addMinutes, mondayOf, parseIsoDate, toIsoDate } from '../../common/week';
import { sortName } from '../customer/customerText';
import { distanceText } from '../location/distanceText';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { RouteMap, type MapStop } from './RouteMap';
import backLink from '../../ui/BackLink.module.css';
import styles from './RoutePage.module.css';
import { routePath } from './routePaths';
import { RouteSkeleton } from './RouteSkeleton';
import { useDayRoute, type DayRoute } from './useDayRoute';

/**
 * The route of a day, from the departure address of the administrator to the customers of the day in their order, and
 * back: the stops on the left, numbered like their markers on the map on the right.
 */
export function RoutePage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const day = parseIsoDate(useParams().day);
  const route = useDayRoute(day);

  if (day === null) {
    return (
      <p role="alert" className={styles.alert}>
        {t('route.invalidDay')}
      </p>
    );
  }
  const road = route.data?.road;
  const title = dayTitle(day);

  return (
    <>
      <div>
        <Link to={appointmentsPath({ week: toIsoDate(mondayOf(day)) })} className={backLink.back}>
          {t('route.back')}
        </Link>
        <div className={pageHeader.bar}>
          <h1 className={pageHeader.title}>
            {t('route.title', { day: title.charAt(0).toLowerCase() + title.slice(1) })}
            {road !== undefined && ' '}
            {road !== undefined && (
              <span className={styles.total}>
                {t('route.total', { distance: distanceText(t, road.meters), time: travelTimeText(t, road.seconds) })}
              </span>
            )}
          </h1>
          <div className={styles.tools}>
            <button
              type="button"
              className={styles.arrow}
              aria-label={t('route.previousDay')}
              onClick={() => {
                void navigate(routePath(toIsoDate(addDays(day, -1))));
              }}
            >
              <span aria-hidden="true">{t('appointments.previousSymbol')}</span>
            </button>
            <button
              type="button"
              className={styles.arrow}
              aria-label={t('route.nextDay')}
              onClick={() => {
                void navigate(routePath(toIsoDate(addDays(day, 1))));
              }}
            >
              <span aria-hidden="true">{t('appointments.nextSymbol')}</span>
            </button>
          </div>
        </div>
      </div>
      <LoadingNotice loading={route.isPending} />
      <div className={styles.card}>
        {route.isError ? (
          <p role="alert" className={styles.alert}>
            {t('route.loadError')}
          </p>
        ) : route.data === undefined ? (
          <RouteSkeleton />
        ) : (
          <RouteContent key={toIsoDate(day)} route={route.data} />
        )}
      </div>
    </>
  );
}

function RouteContent({ route }: { route: DayRoute }) {
  const { t } = useTranslation();
  const [selected, setSelected] = useState<number | null>(null);
  const { departure, stops, road } = route;
  const mapStops = useMemo(
    () =>
      stops.flatMap(({ appointment, location }, index): MapStop[] =>
        location === undefined
          ? []
          : [{ number: index + 1, label: `${String(index + 1)} · ${sortName(appointment.customer)}`, location }],
      ),
    [stops],
  );

  function select(number: number) {
    setSelected(number);
    document.getElementById(`route-stop-${String(number)}`)?.scrollIntoView({ block: 'nearest' });
  }

  return (
    <>
      <div className={styles.side}>
        {departure === undefined && (
          <p className={styles.message}>
            {t('route.noDeparture')}{' '}
            <Link to={ADMINS_PATH} className={styles.link}>
              {t('route.noDepartureLink')}
            </Link>
          </p>
        )}
        {departure !== undefined && departure.location === undefined && (
          <p className={styles.message}>{t('route.departureNotLocated')}</p>
        )}
        {stops.length === 0 ? (
          <p className={styles.message}>{t('route.empty')}</p>
        ) : (
          <>
            {road === undefined && departure?.location !== undefined && mapStops.length > 0 && (
              <p role="alert" className={styles.alert}>
                {t('route.noRoad')}
              </p>
            )}
            <ol className={styles.stops}>
              {departure !== undefined && <Place label={t('route.departure')} address={departure.address} />}
              {stops.map(({ appointment, location }, index) => {
                const number = index + 1;
                const startsAt = inFrance(appointment.startsAt);
                return (
                  <li key={appointment.id}>
                    <button
                      type="button"
                      id={`route-stop-${String(number)}`}
                      className={styles.stop}
                      aria-pressed={selected === number}
                      disabled={location === undefined}
                      onClick={() => {
                        select(number);
                      }}
                    >
                      <span className={styles.number}>{number}</span>
                      <span>
                        <span className={styles.time}>
                          {t('appointments.timeRange', {
                            start: timeText(t, startsAt),
                            end: timeText(t, addMinutes(startsAt, appointment.durationMinutes)),
                          })}
                        </span>
                        <span className={styles.name}>{sortName(appointment.customer)}</span>
                        <span className={styles.town}>{townOf(appointment.customer.address)}</span>
                        {location === undefined && <span className={styles.missing}>{t('route.notLocated')}</span>}
                      </span>
                    </button>
                  </li>
                );
              })}
              {departure !== undefined && <Place label={t('route.return')} address={departure.address} />}
            </ol>
          </>
        )}
      </div>
      <RouteMap
        departure={departure?.location}
        stops={mapStops}
        line={road?.line}
        selected={selected}
        onSelect={select}
      />
    </>
  );
}

/** The departure or the return: the address of the administrator. */
function Place({ label, address }: { label: string; address: string }) {
  const { t } = useTranslation();
  return (
    <li className={styles.place}>
      <span className={styles.homeNumber} aria-hidden="true">
        {t('route.homeSymbol')}
      </span>
      <span>
        <span className={styles.time}>{label}</span>
        <span className={styles.name}>{address}</span>
      </span>
    </li>
  );
}
