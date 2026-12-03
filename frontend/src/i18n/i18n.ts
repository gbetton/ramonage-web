import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import fr from './locales/fr.json';

export const defaultNS = 'translation';
export const resources = { fr: { translation: fr } } as const;

void i18n.use(initReactI18next).init({
  lng: 'fr',
  fallbackLng: 'fr',
  resources,
  defaultNS,
  interpolation: {
    // React already escapes the values it renders.
    escapeValue: false,
  },
});

export default i18n;
