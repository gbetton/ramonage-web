import { afterEach, describe, expect, it } from 'vitest';
import { csrfMiddleware } from './client';

function headerSent(method: string): string | null {
  const request = new Request('http://localhost/api/logout', { method });
  const options = {} as Parameters<NonNullable<typeof csrfMiddleware.onRequest>>[0];
  void csrfMiddleware.onRequest?.({ ...options, request });
  return request.headers.get('X-XSRF-TOKEN');
}

describe('csrfMiddleware', () => {
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
  });

  it('sends the token back on a change', () => {
    document.cookie = 'XSRF-TOKEN=abc123';

    expect(headerSent('POST')).toBe('abc123');
  });

  it('does not send it on a read', () => {
    document.cookie = 'XSRF-TOKEN=abc123';

    expect(headerSent('GET')).toBeNull();
  });

  it('sends nothing before the back end gives a token', () => {
    expect(headerSent('POST')).toBeNull();
  });
});
