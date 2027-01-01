import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/client';
import { personalDataFile } from './personalDataFile';
import { useSpaceAnswer } from './useSpaceAnswer';

/** How long the file stays within reach of the browser, which may start to save it a little later. */
const FILE_KEPT_MS = 60_000;

/** Downloads what is kept about the signed-in customer, read at that moment, as a file. */
export function useDownloadPersonalData() {
  const { t } = useTranslation();
  const answer = useSpaceAnswer();
  return useMutation({
    mutationFn: async () => {
      const data = await answer('Personal data', apiClient.GET('/customer-space/personal-data'));
      save(personalDataFile(t, data, new Date()), t('customerSpace.personalData.fileName'));
    },
  });
}

/** Has the browser save the page under this name, as from a link. */
function save(page: string, fileName: string) {
  const url = URL.createObjectURL(new Blob([page], { type: 'text/html' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  setTimeout(() => {
    URL.revokeObjectURL(url);
  }, FILE_KEPT_MS);
}
