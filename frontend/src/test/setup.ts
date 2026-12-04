import '@testing-library/jest-dom/vitest';
import '../i18n/i18n';

// jsdom does not implement modal dialogs yet: open and close them with the open attribute only.
HTMLDialogElement.prototype.showModal = function showModal(this: HTMLDialogElement) {
  this.open = true;
};
HTMLDialogElement.prototype.close = function close(this: HTMLDialogElement) {
  this.open = false;
};
