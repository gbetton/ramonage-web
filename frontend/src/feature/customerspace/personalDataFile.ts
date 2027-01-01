import type { TFunction } from 'i18next';
import type { components } from '../../api/schema';
import { slotText, visitInSentence, visitText } from './visitText';

export type PersonalData = components['schemas']['SpacePersonalData'];

/**
 * The file is read on its own, without the style sheets of the app: the colors are those of global.css. A cell is wide
 * enough for the words of the app, and only cuts a longer one, typed by someone.
 */
const STYLE = `
body { margin: 0; background: #ffffff; color: #1c1917; font: 15px/1.5 system-ui, sans-serif; }
main { box-sizing: border-box; max-width: 800px; margin: 0 auto; padding: 32px 20px; }
header { padding-bottom: 20px; border-bottom: 2px solid #1c1917; }
header p { margin: 0; color: #57534e; }
header .company { font-weight: 600; color: #9a3412; }
h1 { margin: 4px 0; font-size: 28px; line-height: 1.2; }
h2 { margin: 28px 0 8px; font-size: 18px; break-after: avoid; }
p { margin: 0; }
.table { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; }
tr { break-inside: avoid; }
th, td { padding: 8px 12px 8px 0; border-bottom: 1px solid #e7e5e4; text-align: left; vertical-align: top; }
th { font-weight: 600; color: #57534e; }
th[scope="row"] { width: 32%; font-weight: 400; }
td { min-width: 6em; }
td, .notes { overflow-wrap: anywhere; white-space: pre-line; }
`;

const ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };

/** What was typed by someone, as a text that the browser never reads as HTML. */
function escaped(text: string): string {
  return text.replace(/[&<>"']/g, (character) => ESCAPES[character] ?? character);
}

/**
 * The data kept about the customer as an HTML page, which opens on any phone or computer and prints. It holds the same
 * data as JSON, in the element `data`, for software.
 */
export function personalDataFile(t: TFunction, data: PersonalData, createdAt: Date): string {
  const title = escaped(t('customerSpace.personalData.title'));
  const name = [data.firstName, data.lastName].filter((part) => part !== undefined).join(' ');
  const created = t('customerSpace.personalData.createdAt', { name, date: visitInSentence(t, createdAt) });
  return `<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${title}</title>
<style>${STYLE}</style>
</head>
<body>
<main>
<header>
<p class="company">${escaped(`${t('company.name')} · ${t('company.title')}`)}</p>
<h1>${title}</h1>
<p>${escaped(created)}</p>
</header>
${sections(t, data).join('\n')}
</main>
<script type="application/json" id="data">${json(data)}</script>
</body>
</html>
`;
}

/** The data as JSON, which cannot close the element that holds it. */
function json(data: PersonalData): string {
  return JSON.stringify(data, null, 2).replaceAll('<', '\\u003c');
}

function sections(t: TFunction, data: PersonalData): string[] {
  const services = (kinds: PersonalData['appointments'][number]['services']) =>
    kinds.map((kind) => t(`services.${kind}.name`)).join(', ');
  const inserts = (types: PersonalData['inserts']) =>
    types.map((type) => t(`customers.appliance.insert.${type}`)).join(', ');
  const moment = (date: string) => visitText(t, new Date(date));
  const none = t('customerSpace.personalData.none');

  /** A part of the file, under its title. */
  const section = (part: string, content: string) => `<section>\n<h2>${escaped(part)}</h2>\n${content}\n</section>`;
  const paragraph = (text: string) => `<p class="notes">${escaped(text)}</p>`;
  /** Each label with its value, those without a value left out. */
  const values = (rows: [string, string | undefined][]) =>
    table(
      rows
        .filter((row): row is [string, string] => row[1] !== undefined && row[1] !== '')
        .map(([label, value]) => `<th scope="row">${escaped(label)}</th><td>${escaped(value)}</td>`),
    );
  /** A line for each item, or that there is none. */
  const list = (columns: string[], rows: string[][]) =>
    rows.length === 0
      ? paragraph(none)
      : table(
          rows.map((row) => row.map((cell) => `<td>${escaped(cell)}</td>`).join('')),
          columns.map((column) => `<th scope="col">${escaped(column)}</th>`).join(''),
        );

  return [
    section(
      t('customerSpace.personalData.contactDetails'),
      values([
        [t('customerSpace.personalData.firstName'), data.firstName],
        [t('customerSpace.personalData.lastName'), data.lastName],
        [t('customers.field.phone'), data.phone],
        [t('customers.field.email'), data.email],
        [t('customers.field.address'), data.address],
      ]),
    ),
    section(
      t('customerSpace.installation'),
      values([
        [t('customers.field.inserts'), inserts(data.inserts)],
        [
          t('customers.field.heatingSystems'),
          data.heatingSystems.map((system) => t(`customers.appliance.heatingSystem.${system}`)).join(', '),
        ],
        [
          t('customerSpace.fluePipe'),
          data.fluePipe ? t('customers.appliance.fluePipe.yes') : t('customers.appliance.fluePipe.no'),
        ],
      ]),
    ),
    section(t('customerSpace.personalData.notes'), paragraph(data.notes ?? none)),
    section(
      t('customerSpace.personalData.appointments'),
      list(
        [
          t('customerSpace.personalData.date'),
          t('customerSpace.personalData.services'),
          t('customerSpace.personalData.appointmentNotes'),
        ],
        data.appointments.map((appointment) => [
          slotText(t, appointment),
          services(appointment.services),
          appointment.notes ?? '',
        ]),
      ),
    ),
    section(
      t('customerSpace.personalData.appointmentRequests'),
      list(
        [
          t('customerSpace.personalData.sentAt'),
          t('customerSpace.personalData.services'),
          t('customerSpace.personalData.slots'),
          t('customerSpace.personalData.message'),
          t('customerSpace.personalData.answer'),
        ],
        data.appointmentRequests.map((request) => [
          moment(request.sentAt),
          services(request.services),
          request.slots.map(moment).join('\n'),
          request.message ?? '',
          t(`customerSpace.personalData.state.${request.state}`),
        ]),
      ),
    ),
    // Only for who was first called back: most customers never asked for it.
    ...data.callbackRequests.map((request) =>
      section(
        t('customerSpace.personalData.callbackRequest'),
        values([
          [t('customerSpace.personalData.sentAt'), moment(request.sentAt)],
          [t('customerSpace.personalData.firstName'), request.firstName],
          [t('customerSpace.personalData.lastName'), request.lastName],
          [t('customers.field.phone'), request.phone],
          [t('customerSpace.personalData.town'), request.town],
          [t('customerSpace.personalData.services'), services(request.services)],
          [t('customers.field.inserts'), inserts(request.inserts)],
        ]),
      ),
    ),
    ...(data.lastSignInAt === undefined
      ? []
      : [
          section(
            t('customerSpace.account.title'),
            values([[t('customerSpace.personalData.lastSignInAt'), moment(data.lastSignInAt)]]),
          ),
        ]),
  ];
}

/**
 * The rows, already in HTML, in a table that scrolls by itself on a narrow screen. Its head, if any, is printed again
 * on each page that it covers.
 */
function table(rows: string[], head?: string): string {
  const lines = (cells: string[]) => cells.map((row) => `<tr>${row}</tr>`).join('\n');
  const thead = head === undefined ? '' : `<thead>\n${lines([head])}\n</thead>\n`;
  return `<div class="table"><table>\n${thead}<tbody>\n${lines(rows)}\n</tbody>\n</table></div>`;
}
