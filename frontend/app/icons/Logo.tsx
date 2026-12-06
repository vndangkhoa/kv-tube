'use client';

interface LogoProps {
  size?: number;
  showText?: boolean;
  region?: string;
  className?: string;
}

export default function Logo({ size = 24, showText = true, region, className }: LogoProps) {
  const iconWidth = Math.round(size * 1.25);
  const iconHeight = Math.round(size * 0.94);

  return (
    <div
      className={className}
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: '8px',
        userSelect: 'none',
      }}
    >
      {/* Cinema Crimson Rounded Squircle Play Emblem */}
      <svg
        width={iconWidth}
        height={iconHeight}
        viewBox="0 0 32 24"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        style={{ flexShrink: 0 }}
        aria-hidden="true"
      >
        <rect x="0.5" y="0.5" width="31" height="23" rx="7.5" fill="#D70015" />
        <rect
          x="0.5"
          y="0.5"
          width="31"
          height="23"
          rx="7.5"
          stroke="rgba(255,255,255,0.22)"
          strokeWidth="1"
        />
        <path
          d="M13 7.8C13 7.2 13.66 6.84 14.16 7.16L20.76 11.36C21.22 11.65 21.22 12.35 20.76 12.64L14.16 16.84C13.66 17.16 13 16.8 13 16.2V7.8Z"
          fill="#FFFFFF"
        />
      </svg>

      {showText && (
        <div className="yt-logo-wordmark" style={{ display: 'inline-flex', alignItems: 'baseline', gap: '3px' }}>
          <span
            style={{
              fontSize: '18px',
              fontWeight: 700,
              letterSpacing: '-0.03em',
              fontFamily: 'var(--kv-font-sans)',
              lineHeight: '20px',
              color: 'var(--kv-text-primary)',
            }}
          >
            KV-Tube
          </span>
          {region && (
            <span
              style={{
                fontSize: '11px',
                fontWeight: 500,
                color: 'var(--kv-text-tertiary)',
                lineHeight: '12px',
              }}
            >
              {region}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
