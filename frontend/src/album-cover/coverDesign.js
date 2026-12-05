/**
 * Generated album covers: the same artist + album always gets the same design, with no images
 * to download and nothing to store. Real cover art isn't available for this catalogue (small
 * Free Music Archive releases plus ~1M synthetic albums), so each cover is drawn from a hash.
 */

/** FNV-1a: a small, fast 32-bit string hash. Not for security, only for spreading inputs out. */
function hash(text) {
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return h >>> 0;
}

/** mulberry32: a seeded random number generator, so one hash gives a whole sequence of choices. */
function seededRandom(seed) {
  let a = seed;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export const MOTIFS = ['sunset', 'rings', 'stripes', 'orbs', 'dots', 'waves'];

/**
 * Everything needed to draw one cover. Keyed on artist and album together, because many
 * different songs share an album name like "Single".
 */
export function coverDesign(artist = '', album = '') {
  const key = `${artist.trim().toLowerCase()}\u0000${album.trim().toLowerCase()}`;
  const rand = seededRandom(hash(key));
  const between = (min, max) => min + rand() * (max - min);

  const hue = between(0, 360);
  // The second colour sits 40-160 degrees round the colour wheel: related, but clearly different
  const hue2 = (hue + between(40, 160)) % 360;
  const hsl = (h, s, l) => `hsl(${h.toFixed(0)} ${s.toFixed(0)}% ${l.toFixed(0)}%)`;

  return {
    motif: MOTIFS[Math.floor(rand() * MOTIFS.length)],
    background: [hsl(hue, between(45, 70), between(14, 24)), hsl(hue2, between(45, 70), between(26, 38))],
    accent: hsl(hue2, between(65, 90), between(58, 70)),
    accent2: hsl(hue, between(65, 90), between(55, 68)),
    gradientAngle: Math.floor(between(0, 360)),
    // Extra random numbers for the motif's layout (positions, counts, sizes)
    params: Array.from({ length: 6 }, rand),
  };
}
