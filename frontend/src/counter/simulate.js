// TEST MODE ONLY: moves a pretend bus along a route so the map can be tried without driving. Always sent with simulated=true.
const R = 6371000;
const rad = (d) => (d * Math.PI) / 180;
export function distanceM(a, b) {
  const dp = rad(b[0] - a[0]), dl = rad(b[1] - a[1]);
  const h = Math.sin(dp / 2) ** 2 + Math.cos(rad(a[0])) * Math.cos(rad(b[0])) * Math.sin(dl / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}

/** Point after travelling `meters` along path ([[lat, lon], ...]); goes back and forth at the ends. */
export function pointAlong(path, meters) {
  if (!path || path.length < 2) return null;
  const seg = [];
  let total = 0;
  for (let i = 1; i < path.length; i++) { const d = distanceM(path[i - 1], path[i]); seg.push(d); total += d; }
  if (total === 0) return { lat: path[0][0], lon: path[0][1] };
  const cycle = total * 2;
  let m = ((meters % cycle) + cycle) % cycle;
  if (m > total) m = cycle - m;
  for (let i = 0; i < seg.length; i++) {
    if (m <= seg[i] || i === seg.length - 1) {
      const f = seg[i] === 0 ? 0 : Math.min(1, m / seg[i]);
      return { lat: path[i][0] + (path[i + 1][0] - path[i][0]) * f, lon: path[i][1] + (path[i + 1][1] - path[i][1]) * f };
    }
    m -= seg[i];
  }
  return { lat: path[path.length - 1][0], lon: path[path.length - 1][1] };
}
