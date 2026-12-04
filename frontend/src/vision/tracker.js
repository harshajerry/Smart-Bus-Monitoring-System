// Person tracking (pure JavaScript). A person keeps the same ID while they move, and for a short time even when
// they disappear from the picture (maxMissingMs). After that the ID is forgotten, and the same person gets a new ID.
// Detection boxes: { x1, y1, x2, y2, score }.  Tracks: same + { id, cx, cy }.

function iou(a, b) {
  const ix = Math.max(0, Math.min(a.x2, b.x2) - Math.max(a.x1, b.x1));
  const iy = Math.max(0, Math.min(a.y2, b.y2) - Math.max(a.y1, b.y1));
  const inter = ix * iy;
  const union = (a.x2 - a.x1) * (a.y2 - a.y1) + (b.x2 - b.x1) * (b.y2 - b.y1) - inter;
  return union > 0 ? inter / union : 0;
}

/** Removes duplicate boxes drawn around the same person (keeps the most confident one). */
export function nms(dets, threshold = 0.55) {
  const sorted = [...dets].sort((a, b) => b.score - a.score);
  const keep = [];
  for (const d of sorted) if (keep.every((k) => iou(k, d) < threshold)) keep.push(d);
  return keep;
}

export class CentroidTracker {
  constructor({ maxMissingMs = 2000 } = {}) {
    this.maxMissingMs = maxMissingMs;
    this.nextId = 1;
    this.objects = new Map(); // id -> { box, lastSeen }
  }

  reset() { this.objects.clear(); }

  /** maxDistance: how far (pixels) a person may move between two detections and still be the same person. */
  update(dets, maxDistance = 120, nowMs = Date.now()) {
    const cents = dets.map((d) => [(d.x1 + d.x2) / 2, (d.y1 + d.y2) / 2]);
    const pairs = [];
    for (const [id, o] of this.objects) {
      const ox = (o.box.x1 + o.box.x2) / 2, oy = (o.box.y1 + o.box.y2) / 2;
      cents.forEach((c, j) => pairs.push([Math.hypot(ox - c[0], oy - c[1]), id, j]));
    }
    pairs.sort((a, b) => a[0] - b[0]);
    const usedIds = new Set(), usedDets = new Set(), out = [];
    for (const [dist, id, j] of pairs) {
      if (dist > maxDistance || usedIds.has(id) || usedDets.has(j)) continue;
      usedIds.add(id); usedDets.add(j);
      this.objects.set(id, { box: dets[j], lastSeen: nowMs });
      out.push(this._track(id, dets[j]));
    }
    for (const [id, o] of this.objects) {
      if (!usedIds.has(id) && nowMs - o.lastSeen > this.maxMissingMs) this.objects.delete(id);
    }
    dets.forEach((d, j) => {
      if (usedDets.has(j)) return;
      const id = this.nextId++;
      this.objects.set(id, { box: d, lastSeen: nowMs });
      out.push(this._track(id, d));
    });
    return out;
  }

  _track(id, d) {
    return { id, x1: d.x1, y1: d.y1, x2: d.x2, y2: d.y2, score: d.score, cx: (d.x1 + d.x2) / 2, cy: (d.y1 + d.y2) / 2 };
  }
}
