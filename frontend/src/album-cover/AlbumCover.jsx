import React, { memo, useId, useMemo } from 'react';
import { coverDesign } from './coverDesign';

/** The pattern in the middle of the cover; drawn on a 100 x 100 canvas. */
function Motif({ motif, accent, accent2, params: [p1, p2, p3, p4, p5], id }) {
  switch (motif) {
    case 'sunset': {
      // A sun low on the horizon, with horizontal gaps cut out of it by a mask
      const cy = 52 + p1 * 14;
      const r = 24 + p2 * 10;
      return (
        <g>
          <mask id={`${id}-gaps`}>
            <rect width="100" height="100" fill="#fff" />
            {[0, 1, 2, 3].map((i) => (
              <rect key={i} x="0" y={cy + 2 + i * 6} width="100" height={1.2 + i * 0.9} fill="#000" />
            ))}
          </mask>
          <circle cx={30 + p3 * 40} cy={cy} r={r} fill={accent} mask={`url(#${id}-gaps)`} />
        </g>
      );
    }
    case 'rings': {
      const cx = 25 + p1 * 50;
      const cy = 25 + p2 * 40;
      return (
        <g fill="none" strokeWidth={2 + p3 * 2}>
          {[0, 1, 2, 3, 4, 5].map((i) => (
            <circle key={i} cx={cx} cy={cy} r={8 + i * (9 + p4 * 4)}
              stroke={i % 2 ? accent2 : accent} opacity={1 - i * 0.13} />
          ))}
        </g>
      );
    }
    case 'stripes': {
      const angle = [-45, -30, 30, 45, 60][Math.floor(p1 * 5)];
      const gap = 9 + p2 * 6;
      return (
        <g transform={`rotate(${angle} 50 50)`}>
          {Array.from({ length: 14 }, (_, i) => (
            <rect key={i} x={-60 + i * gap} y="-40" width={gap * (0.3 + p3 * 0.3)} height="180"
              fill={i % 3 === 0 ? accent2 : accent} opacity={0.55 + (i % 2) * 0.35} />
          ))}
        </g>
      );
    }
    case 'orbs':
      return (
        <g style={{ mixBlendMode: 'screen' }}>
          <circle cx={25 + p1 * 30} cy={30 + p2 * 25} r={22 + p3 * 10} fill={accent} opacity="0.85" />
          <circle cx={45 + p4 * 30} cy={40 + p5 * 25} r={18 + p1 * 12} fill={accent2} opacity="0.8" />
          <circle cx={30 + p5 * 40} cy={60 + p3 * 15} r={10 + p2 * 8} fill="#fff" opacity="0.25" />
        </g>
      );
    case 'dots': {
      // A grid of dots that grow towards one corner
      const n = 7;
      const step = 100 / n;
      const fx = p1 * 100;
      const fy = p2 * 100;
      return (
        <g>
          {Array.from({ length: n * n }, (_, i) => {
            const x = step / 2 + (i % n) * step;
            const y = step / 2 + Math.floor(i / n) * step;
            const d = Math.hypot(x - fx, y - fy) / 141;
            return <circle key={i} cx={x} cy={y} r={Math.max(0.6, (1 - d) * step * 0.42)}
              fill={(i + Math.floor(p3 * 3)) % 4 === 0 ? accent2 : accent} />;
          })}
        </g>
      );
    }
    case 'waves':
    default: {
      const amp = 4 + p1 * 6;
      const freq = 1 + Math.floor(p2 * 3);
      return (
        <g fill="none" strokeWidth={2.5 + p3 * 2} strokeLinecap="round">
          {[0, 1, 2, 3, 4, 5, 6].map((i) => {
            const y0 = 18 + i * 11;
            let d = `M -5 ${y0}`;
            for (let x = 0; x <= 105; x += 5) {
              d += ` L ${x} ${(y0 + Math.sin((x / 100) * Math.PI * 2 * freq + i * p4 * 2) * amp).toFixed(2)}`;
            }
            return <path key={i} d={d} stroke={i % 2 ? accent2 : accent} opacity={0.5 + (i % 3) * 0.25} />;
          })}
        </g>
      );
    }
  }
}

/** A generated cover for one album. Fills its container (give the container a size). */
const AlbumCover = memo(({ artist, album, className = '' }) => {
  const design = useMemo(() => coverDesign(artist, album), [artist, album]);
  const id = useId(); // gradient and mask ids must be unique on the page
  const [bg1, bg2] = design.background;

  return (
    <svg
      className={`album-cover ${className}`}
      viewBox="0 0 100 100"
      preserveAspectRatio="xMidYMid slice"
      role="img"
      aria-label={`Cover for ${album || 'unknown album'}${artist ? ` by ${artist}` : ''}`}
    >
      <defs>
        <linearGradient id={`${id}-bg`} gradientTransform={`rotate(${design.gradientAngle} 0.5 0.5)`}>
          <stop offset="0" stopColor={bg1} />
          <stop offset="1" stopColor={bg2} />
        </linearGradient>
      </defs>
      <rect width="100" height="100" fill={`url(#${id}-bg)`} />
      <Motif {...design} id={id} />
    </svg>
  );
});

AlbumCover.displayName = 'AlbumCover';

export default AlbumCover;
