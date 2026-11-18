// Load test for the catalogue API: search, song lookup and list pages.
//
//   MODE=search VUS=20 DUR=20s k6 run scripts/k6-catalog.js
//
// MODE=search: 80% of searches use 40 popular terms (these repeat, so a cache helps),
//              20% use one of ~9,000 rare artist names (the long tail, mostly cache misses).
// MODE=song:   GET /songs/{id} over a hot set of 2,000 songs.
// MODE=pages:  the first 50 pages of the catalogue.
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE || 'http://localhost:5001/api/music/songs';
const MODE = __ENV.MODE || 'search';

export const options = {
  vus: Number(__ENV.VUS || 20),
  duration: __ENV.DUR || '20s',
  summaryTrendStats: ['min', 'med', 'avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

const WORDS = ['love', 'night', 'dream', 'fire', 'summer', 'heart', 'rain', 'shadow', 'gold', 'river',
  'electric', 'midnight', 'broken', 'wild', 'silver', 'ocean', 'neon', 'paper', 'stone', 'velvet'];
const PAIRS = ['velvet thunder', 'midnight rain', 'neon city', 'golden owls', 'cosmic foxes',
  'silver moon', 'broken heart', 'wild river', 'paper ghost', 'ocean storm'];
const ARTISTS = ['tigers 123', 'wolves 7', 'pilots 250', 'saints 42', 'ravens 99',
  'kings 310', 'owls 18', 'giants 404', 'monks 77', 'sailors 12'];
const POPULAR = [...WORDS, ...PAIRS, ...ARTISTS];
const NOUNS = ['wolves', 'kings', 'riders', 'sisters', 'machines', 'foxes', 'pilots', 'saints', 'tigers',
  'owls', 'dreamers', 'strangers', 'satellites', 'lovers', 'giants', 'monks', 'sailors', 'ravens'];

const pick = (arr) => arr[Math.floor(Math.random() * arr.length)];

export default function () {
  let url;
  if (MODE === 'search') {
    const q = Math.random() < 0.8
      ? pick(POPULAR)
      : `${pick(NOUNS)} ${1 + Math.floor(Math.random() * 500)}`;
    url = `${BASE}/search?q=${encodeURIComponent(q)}`;
  } else if (MODE === 'song') {
    url = `${BASE}/gen-${1 + Math.floor(Math.random() * 2000)}`;
  } else {
    url = `${BASE}?page=${Math.floor(Math.random() * 50)}`;
  }
  check(http.get(url), { '200': (r) => r.status === 200 });
}
