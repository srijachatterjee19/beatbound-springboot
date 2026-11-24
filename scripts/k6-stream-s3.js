// Load test for streaming in S3 mode (USE_LOCAL=false). One "play" is two requests:
//   1. GET /api/music/stream/{id} on the backend -> { url } (a presigned S3 link)
//   2. GET <url> on S3                           -> the audio
// Each step is timed separately, so backend time and S3 time can be compared.
//
//   MODE=link  VUS=10 DUR=20s k6 run scripts/k6-stream-s3.js   # step 1 only: all the backend does in S3 mode
//   MODE=range VUS=10 DUR=20s k6 run scripts/k6-stream-s3.js   # step 1 + a 256 KB Range request (start / seek)
//   MODE=full  VUS=5  DUR=20s k6 run scripts/k6-stream-s3.js   # step 1 + the whole file
//
// range and full download real bytes from S3, which AWS bills as data transfer out (the first
// 100 GB a month are free). The end-of-run summary shows how much was downloaded (audio_bytes).
// S3 timings include this machine's internet connection, so they measure "S3 as seen from here".
import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const BASE = __ENV.BASE || 'http://localhost:5001';
const MODE = __ENV.MODE || 'range';
const CHUNK = 256 * 1024;
// Sizes of the uploaded files, so a Range request always stays inside the file
const SONGS = [
  { id: 1, size: 5079298 },
  { id: 2, size: 7467885 },
];

export const options = {
  vus: Number(__ENV.VUS || 10),
  duration: __ENV.DUR || '20s',
  discardResponseBodies: true, // the audio isn't needed, only its size
  summaryTrendStats: ['min', 'med', 'avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

const linkMs = new Trend('link_ms', true);            // backend: time to get the presigned link
const audioTtfbMs = new Trend('audio_ttfb_ms', true); // S3: time to first byte of audio
const audioMs = new Trend('audio_ms', true);          // S3: whole audio request
const playMs = new Trend('play_ms', true);            // both steps: click to audio received
const audioBytes = new Counter('audio_bytes');
const playOk = new Rate('play_ok');

export default function () {
  const song = SONGS[Math.floor(Math.random() * SONGS.length)];

  const link = http.get(`${BASE}/api/music/stream/${song.id}`, {
    responseType: 'text', // keep this body: it has the url
    tags: { step: 'link' },
  });
  linkMs.add(link.timings.duration);
  const url = link.status === 200 ? link.json('url') : null;
  const gotLink = check(link, {
    'link 200': (r) => r.status === 200,
    'link has url (S3 mode)': () => typeof url === 'string',
  });
  if (!gotLink || MODE === 'link') {
    playOk.add(gotLink);
    return;
  }

  let audio;
  if (MODE === 'full') {
    audio = http.get(url, { tags: { step: 'audio', name: 's3-full' } });
  } else {
    const start = Math.floor(Math.random() * (song.size - CHUNK));
    audio = http.get(url, {
      headers: { Range: `bytes=${start}-${start + CHUNK - 1}` },
      tags: { step: 'audio', name: 's3-range' },
    });
  }
  const expected = MODE === 'full' ? 200 : 206;
  const ok = check(audio, {
    [`audio ${expected}`]: (r) => r.status === expected,
    'audio/mpeg': (r) => (r.headers['Content-Type'] || '').includes('audio/mpeg'),
  });

  audioTtfbMs.add(audio.timings.waiting);
  audioMs.add(audio.timings.duration);
  playMs.add(link.timings.duration + audio.timings.duration);
  audioBytes.add(Number(audio.headers['Content-Length'] || 0));
  playOk.add(ok);
}
