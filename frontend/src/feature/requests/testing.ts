import type { ApiResponses } from '../../test/api';
import { simplify } from '../customer/testing';
import { isToHandle, type ReceivedCallbackRequest } from './useCallbackRequests';

/**
 * The reads of a back end whose requests are [current] at each request, in the order of the list: the pages of ten,
 * those to handle first, searched as the back end does. The menu also counts [appointmentRequests].
 */
export function callbackRequestReads(current: () => ReceivedCallbackRequest[], appointmentRequests = 0): ApiResponses {
  return {
    'GET /waiting-counts': () =>
      Response.json({ callbackRequests: current().filter(isToHandle).length, appointmentRequests }),
    'GET /callback-requests/page': (request) => {
      const query = new URL(request.url).searchParams;
      const page = Number(query.get('page') ?? '1');
      const wanted = simplify(query.get('search') ?? '');
      const matching = current().filter(({ lastName, firstName, phone, town }) =>
        [`${lastName} ${firstName}`, `${firstName} ${lastName}`, phone, town].some((field) =>
          simplify(field).includes(wanted),
        ),
      );
      const toHandle = matching.filter(isToHandle);
      const found = [...toHandle, ...matching.filter((request) => !isToHandle(request))];
      return Response.json({
        requests: found.slice((page - 1) * 10, page * 10),
        total: found.length,
        toHandle: toHandle.length,
        pageSize: 10,
      });
    },
  };
}
