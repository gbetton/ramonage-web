import '@testing-library/jest-dom/vitest';
import '../i18n/i18n';

// jsdom does not implement modal dialogs yet: open and close them with the open attribute only.
HTMLDialogElement.prototype.showModal = function showModal(this: HTMLDialogElement) {
  this.open = true;
};
HTMLDialogElement.prototype.close = function close(this: HTMLDialogElement) {
  this.open = false;
};

// jsdom does not implement pointer capture: no element ever holds the pointer.
Element.prototype.hasPointerCapture = () => false;
Element.prototype.releasePointerCapture = () => undefined;

// jsdom has no layout: nothing to scroll.
Element.prototype.scrollIntoView = () => undefined;
window.scrollTo = () => undefined;
