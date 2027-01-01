import { within } from '@testing-library/react';
import i18next from 'i18next';
import { describe, expect, it } from 'vitest';
import { personalData } from './customerSpaceFixtures';
import { personalDataFile, type PersonalData } from './personalDataFile';

const createdAt = new Date('2027-01-01T19:15:00Z');

/** The file as a browser opens it. */
function open(data: PersonalData): Document {
  return new DOMParser().parseFromString(personalDataFile(i18next.t, data, createdAt), 'text/html');
}

/** The lines of a part of the file, each with its cells; its text when it has no table. */
function part(file: Document, title: string): string[][] | string | null {
  const section = within(file.body).getByText(title, { selector: 'h2' }).parentElement;
  const rows = [...(section?.querySelectorAll('tr') ?? [])];
  return rows.length === 0
    ? (section?.querySelector('p')?.textContent ?? null)
    : rows.map((row) => [...row.children].map((cell) => cell.textContent.replaceAll('\u00a0', ' ')));
}

/** The same data, for software. */
const dataIn = (file: Document) => JSON.parse(file.getElementById('data')?.textContent ?? '') as unknown;

describe('personalDataFile', () => {
  it('holds all that is kept about the customer, to be read', () => {
    const file = open(personalData);

    expect(file.title).toBe('Vos données personnelles');
    expect(file.querySelector('header')?.textContent.replaceAll('\u00a0', ' ')).toContain(
      'Camille Durand · fichier créé le vendredi 1 janvier 2027 à 20 h 15',
    );
    expect(part(file, 'Vos coordonnées')).toEqual([
      ['Prénom', 'Camille'],
      ['Nom', 'Durand'],
      ['Téléphone', '06 39 98 45 67'],
      ['E-mail', 'camille.durand@exemple.fr'],
      ['Adresse', '12 Rue des Lilas 74000 Annecy'],
    ]);
    expect(part(file, 'Vos appareils')).toEqual([
      ['Inserts', 'Bois, Gaz'],
      ['Systèmes de chauffage', 'Poêle à bois'],
      ['Tuyau de raccordement', 'Oui'],
    ]);
    expect(part(file, 'Nos notes à votre sujet')).toBe('Accès par le portail arrière.');
    expect(part(file, 'Vos rendez-vous')).toEqual([
      ['Date', 'Prestations', 'Notes'],
      ['Jeudi 14 janvier 2027 de 9 h à 10 h 30', 'Ramonage, Nettoyage de toit', 'Prévoir la grande échelle.'],
      ['Mardi 13 janvier 2026 de 14 h à 15 h', 'Ramonage', ''],
    ]);
    expect(part(file, 'Vos demandes de rendez-vous')).toEqual([
      ['Envoyée le', 'Prestations', 'Créneaux demandés', 'Message', 'Réponse'],
      [
        'Dimanche 20 décembre 2026 à 18 h',
        'Ramonage',
        'Jeudi 14 janvier 2027 à 9 h\nMercredi 20 janvier 2027 à 14 h 30',
        'Le portail est au fond.',
        'Acceptée',
      ],
    ]);
    expect(part(file, 'Votre demande de rappel')).toEqual([
      ['Envoyée le', 'Vendredi 20 novembre 2026 à 18 h 30'],
      ['Prénom', 'Camille'],
      ['Nom', 'Durand'],
      ['Téléphone', '06 39 98 45 67'],
      ['Commune', 'Annecy'],
      ['Prestations', 'Ramonage'],
    ]);
    expect(part(file, 'Votre compte')).toEqual([['Dernière connexion', 'Vendredi 1 janvier 2027 à 20 h 10']]);
  });

  it('holds the same data for software', () => {
    expect(dataIn(open(personalData))).toEqual(personalData);
  });

  it('says what has nothing, and leaves out what does not concern the customer', () => {
    const file = open({
      lastName: 'Durand',
      phone: '06 39 98 45 67',
      address: 'Annecy',
      inserts: [],
      fluePipe: false,
      heatingSystems: [],
      appointments: [],
      appointmentRequests: [],
      callbackRequests: [],
    });

    expect(part(file, 'Vos coordonnées')).toEqual([
      ['Nom', 'Durand'],
      ['Téléphone', '06 39 98 45 67'],
      ['Adresse', 'Annecy'],
    ]);
    expect(part(file, 'Vos appareils')).toEqual([['Tuyau de raccordement', 'Non']]);
    for (const title of ['Nos notes à votre sujet', 'Vos rendez-vous', 'Vos demandes de rendez-vous']) {
      expect(part(file, title)).toBe("Rien d'enregistré.");
    }
    expect(within(file.body).queryByText('Votre demande de rappel')).not.toBeInTheDocument();
    expect(within(file.body).queryByText('Votre compte')).not.toBeInTheDocument();
  });

  it('keeps what was typed as plain text, in the page and in the data', () => {
    const typed = '</script><script>alert(1)</script><img src=x onerror="alert(2)"> & \'<b>\'';
    const data = {
      ...personalData,
      lastName: typed,
      notes: typed,
      appointmentRequests: personalData.appointmentRequests.map((request) => ({ ...request, message: typed })),
    };

    const file = open(data);

    expect(part(file, 'Nos notes à votre sujet')).toBe(typed);
    expect(file.querySelectorAll('script')).toHaveLength(1);
    expect(file.querySelector('img, b')).toBeNull();
    expect(dataIn(file)).toEqual(data);
  });
});
