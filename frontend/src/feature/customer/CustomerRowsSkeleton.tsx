import skeleton from '../../ui/Skeleton.module.css';

const ROWS = 8;

/** The widths of the outlines, in percent of their column, so that the rows do not all look the same. */
const WIDTHS = [
  [70, 80, 90, 55, 60],
  [55, 80, 75, 70, 45],
  [80, 80, 85, 45, 65],
] as const;

/** Gray outlines of customers, while the first page loads. */
export function CustomerRowsSkeleton() {
  return (
    <tbody aria-hidden="true" data-testid="customers-loading">
      {Array.from({ length: ROWS }, (_, row) => (
        <tr key={row}>
          {(WIDTHS[row % WIDTHS.length] ?? WIDTHS[0]).map((width, column) => (
            <td key={column}>
              <span className={skeleton.bone} style={{ width: `${String(width)}%` }} />
            </td>
          ))}
          <td />
        </tr>
      ))}
    </tbody>
  );
}
