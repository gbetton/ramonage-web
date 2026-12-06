import { divIcon, type LatLngTuple } from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { useEffect, useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { MapContainer, Marker, Polyline, TileLayer, useMap } from 'react-leaflet';
import styles from './RouteMap.module.css';
import type { Location } from './useDayRoute';

/** A place on the map: the departure, or a customer with its number in the day. */
export interface MapStop {
  number: number;
  label: string;
  location: Location;
}

interface RouteMapProps {
  departure: Location | undefined;
  stops: MapStop[];
  /** The road, each point a longitude then a latitude. */
  line: number[][] | undefined;
  selected: number | null;
  onSelect: (number: number) => void;
}

// The tiles of the Plan IGN v2, through the back end: the IGN never sees the users' IP addresses.
const TILES = '/api/map-tiles/{z}/{x}/{y}';
const ROAD_COLOR = '#c2410c';
const PIN_SIZE = 28;
const FRANCE: LatLngTuple = [46.6, 2.4];

/** The route of a day on the Plan IGN: the road, the departure, and each customer numbered in order. */
export function RouteMap({ departure, stops, line, selected, onSelect }: RouteMapProps) {
  const { t } = useTranslation();
  const road = useMemo(
    () => (line ?? []).map(([longitude = 0, latitude = 0]): LatLngTuple => [latitude, longitude]),
    [line],
  );
  const places = useMemo(
    () => [
      ...road,
      ...stops.map(({ location }): LatLngTuple => [location.latitude, location.longitude]),
      ...(departure === undefined ? [] : [[departure.latitude, departure.longitude] as LatLngTuple]),
    ],
    [road, stops, departure],
  );

  // The same icons from one render to the next: a new one would make each marker rebuild its element.
  const homeSymbol = t('route.homeSymbol');
  const homeIcon = useMemo(
    () => divIcon({ className: styles.home, html: homeSymbol, iconSize: [PIN_SIZE, PIN_SIZE] }),
    [homeSymbol],
  );
  // Both looks of each customer's pin, so that selecting one only switches between them.
  const pins = useMemo(
    () =>
      stops.map((stop) => {
        const pin = (className: string) =>
          divIcon({ className, html: String(stop.number), iconSize: [PIN_SIZE, PIN_SIZE] });
        return { stop, plain: pin(styles.pin), highlighted: pin(styles.selected) };
      }),
    [stops],
  );

  return (
    <MapContainer className={styles.map} center={FRANCE} zoom={6} aria-label={t('route.mapLabel')}>
      <TileLayer url={TILES} attribution={t('route.attribution')} maxZoom={19} />
      <FitBounds places={places} />
      {road.length > 0 && <Polyline positions={road} pathOptions={{ color: ROAD_COLOR, weight: 4 }} />}
      {departure !== undefined && (
        <Marker
          position={[departure.latitude, departure.longitude]}
          title={t('route.departure')}
          icon={homeIcon}
          keyboard={false}
        />
      )}
      {pins.map(({ stop, plain, highlighted }) => (
        <Marker
          key={stop.number}
          position={[stop.location.latitude, stop.location.longitude]}
          title={stop.label}
          icon={stop.number === selected ? highlighted : plain}
          eventHandlers={{
            click: () => {
              onSelect(stop.number);
            },
          }}
        />
      ))}
    </MapContainer>
  );
}

/** Shows every place of the route, once the route is known. */
function FitBounds({ places }: { places: LatLngTuple[] }) {
  const map = useMap();
  useEffect(() => {
    if (places.length > 0) {
      map.fitBounds(places, { padding: [40, 40], maxZoom: 14 });
    }
  }, [map, places]);
  return null;
}
