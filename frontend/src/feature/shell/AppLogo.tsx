/** The logo of the app: a chimney with a flame; decorative, the app name is always next to it. */
export function AppLogo({ size }: { size: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="var(--color-ember-bright)"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M4 21h16" />
      <path d="M7 21V9l5-5 5 5v12" />
      <path d="M12 17c-1.5 0-2.5-1-2.5-2.3 0-1.5 1.5-2.2 2.5-3.7 1 1.5 2.5 2.2 2.5 3.7 0 1.3-1 2.3-2.5 2.3z" />
    </svg>
  );
}
