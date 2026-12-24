import { render, screen, within } from '@testing-library/react';
import { Activities } from './Activities';

describe('Activities', () => {
  it.each([
    ['Ramonage', /poêle à bois, insert, cheminée ouverte/, /ramoneur/],
    ['Nettoyage de toit', /mousses, lichens et feuilles/i, /feuilles d'un toit/],
  ])('presents "%s" with a text and a picture', (name, text, picture) => {
    render(<Activities />);

    const activity = within(
      screen.getAllByRole('article').find((article) => within(article).queryByRole('heading', { name })) ??
        expect.fail(`"${name}" is missing`),
    );
    expect(activity.getByText(text)).toBeInTheDocument();
    expect(activity.getByRole('img', { name: picture })).toBeInTheDocument();
  });
});
