// Load test for streaming in local mode (USE_LOCAL=true): the server sends the MP3 bytes itself.
//
//   MODE=full     VUS=10 DUR=20s k6 run scripts/k6-stream-local.js   # whole-file downloads (200)
//   MODE=range    VUS=10 DUR=20s k6 run scripts/k6-stream-local.js   # 256 KB Range requests, like seeking (206)
//   MODE=notfound VUS=10 DUR=20s k6 run scripts/k6-stream-local.js   # /stream/999 (404)
//
// Compare with scripts/k6-stream-s3.js (MODE=link) at the same VUS: data_received is what the
// server sent, since k6 only talks to the server in both modes.
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE || 'http://localhost:5001';
const MODE = __ENV.MODE || 'full';

export const options = {
  vus: Number(__ENV.VUS || 10),
  duration: __ENV.DUR || '20s',
  discardResponseBodies: true,
  summaryTrendStats: ['min', 'med', 'avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const id = Math.random() < 0.5 ? 1 : 2;
  if (MODE === 'full') {
    check(http.get(`${BASE}/api/music/stream/${id}`), { '200': (r) => r.status === 200 });
  } else if (MODE === 'range') {
    const start = Math.floor(Math.random() * 4_000_000);
    const r = http.get(`${BASE}/api/music/stream/${id}`, {
      headers: { Range: `bytes=${start}-${start + 262143}` },
    });
    check(r, { '206': (x) => x.status === 206 });
  } else if (MODE === 'notfound') {
    check(http.get(`${BASE}/api/music/stream/999`), { '404': (r) => r.status === 404 });
  }
}
