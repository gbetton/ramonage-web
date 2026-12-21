import { onlineManager } from '@tanstack/react-query';
import { afterEach, describe, expect, it } from 'vitest';
import { createQueryClient } from './queryClient';

describe('createQueryClient', () => {
  afterEach(() => {
    onlineManager.setOnline(true);
  });

  it('fails without a network, rather than waiting for one', async () => {
    onlineManager.setOnline(false);

    const result = createQueryClient().query({
      retry: false,
      queryKey: ['any'],
      queryFn: () => Promise.reject(new TypeError('Failed to fetch')),
    });

    await expect(result).rejects.toThrow('Failed to fetch');
  });
});
