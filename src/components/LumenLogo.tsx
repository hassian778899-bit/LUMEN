export function LumenLogoSvg({ size = 38 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 64 64"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-label="LUMEN optical aperture logo"
    >
      <defs>
        <linearGradient id="lumenBeam" x1="27" y1="32" x2="62" y2="32" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#A855F7" stopOpacity="0.45" />
          <stop offset="100%" stopColor="#A855F7" stopOpacity="0" />
        </linearGradient>
      </defs>
      <path d="M27 32L61 11V53L27 32Z" fill="url(#lumenBeam)" />
      <circle cx="27" cy="32" r="18" stroke="#A855F7" strokeWidth="4" />
      <path d="M27 32L57 18M27 32L57 46" stroke="#C084FC" strokeWidth="2.2" strokeLinecap="round" />
      <circle cx="27" cy="32" r="5" fill="#F4F4F8" />
    </svg>
  );
}
