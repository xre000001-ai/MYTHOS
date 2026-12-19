export function MythosMonogram({ size = 28 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 40 40"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="mythosMetal" x1="0" y1="0" x2="40" y2="40" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="52%" stopColor="#B8BCC6" />
          <stop offset="100%" stopColor="#5C606B" />
        </linearGradient>
      </defs>
      {/* Left architectural pillar */}
      <path d="M5 33V7L11.5 11.2V33H5Z" fill="url(#mythosMetal)" />
      {/* Right architectural pillar */}
      <path d="M35 33V7L28.5 11.2V33H35Z" fill="url(#mythosMetal)" />
      {/* Sculpted diagonal crest */}
      <path d="M11.5 11.2L20 20.5L28.5 11.2L28.5 16.4L20 25.8L11.5 16.4V11.2Z" fill="#F5F3EE" />
      {/* Razor accent horizon cut */}
      <path
        d="M5 7L20 22.8L35 7"
        stroke="var(--mythos-accent)"
        strokeWidth="1.4"
        strokeLinecap="square"
        opacity="0.95"
      />
    </svg>
  );
}

export function MythosWordmark({ compact = false }: { compact?: boolean }) {
  return (
    <span className="inline-flex items-center gap-2.5 select-none">
      <MythosMonogram size={compact ? 22 : 26} />
      <span className="flex flex-col leading-none">
        <span
          className={`font-semibold text-[#F5F3EE] ${
            compact ? 'text-[13px] tracking-[0.38em]' : 'text-[15px] tracking-[0.44em]'
          }`}
        >
          MYTHOS
        </span>
        {!compact && (
          <span
            className="mt-[3px] text-[7.5px] font-medium tracking-[0.52em] uppercase"
            style={{ color: 'var(--mythos-accent)' }}
          >
            CINEMA
          </span>
        )}
      </span>
    </span>
  );
}
