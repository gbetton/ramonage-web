import type { RouteObject } from 'react-router';

/** The screens of an area could not be downloaded: without a network, or after a new version is deployed. */
export class AreaUnavailableError extends Error {}

/** What a route of an area shows, once the screens of the area are downloaded. */
type Screen = Pick<RouteObject, 'Component' | 'element'>;

/** Makes the `lazy` of the routes of an area, from the import of its screens: the browser downloads them once. */
export function lazyArea<Screens>(download: () => Promise<Screens>) {
  return (screenOf: (screens: Screens) => Screen) => async (): Promise<Screen> => {
    let screens: Screens;
    try {
      screens = await download();
    } catch (cause) {
      throw new AreaUnavailableError('The screens of an area could not be downloaded', { cause });
    }
    return screenOf(screens);
  };
}
