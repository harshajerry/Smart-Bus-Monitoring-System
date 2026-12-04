// Virtual-line entry / exit counting for the browser camera page.
//
// A person is tracked; when its centre moves from one side of the line to the other side (passing
// a small "dead zone" around the line so jitter is ignored) one entry or one exit is counted.
//
// mode "single": one door. Moving in the entering direction = entry (+1), the other way = exit (-1).
// mode "two":    two doors in the picture. One half of the picture is the ENTRY door (only entering
//                crossings count there), the other half is the EXIT door (only leaving crossings count there).
//
// orientation "horizontal": the line is horizontal, people cross it moving up/down on screen.
// orientation "vertical":   the line is vertical,   people cross it moving left/right on screen.
// enterIncreasing: entering = moving towards larger coordinates (down / right).

const clamp = (n, lo, hi) => Math.max(lo, Math.min(hi, n));

export class DoorCounter {
  constructor({ capacity = 40, initial = 0, mode = "single", orientation = "horizontal",
    linePos = 0.5, enterIncreasing = true, swapDoors = false, refPoint = "center", minGapMs = 0 } = {}) {
    Object.assign(this, { capacity, mode, orientation, linePos, enterIncreasing, swapDoors, refPoint, minGapMs });
    this.count = clamp(initial, 0, capacity);
    this.entries = 0;
    this.exits = 0;
    this.ignoredExits = 0;
    this.side = new Map();
    this.lastCross = new Map(); // track id -> time of its last counted crossing (ms)
    this.lastDetails = []; // [{kind, id}] for the most recent update() - which tracked person crossed
  }

  configure(opts) {
    Object.assign(this, opts);
    if (opts.capacity !== undefined) this.count = clamp(this.count, 0, this.capacity);
  }

  /** Reset the session totals and set how many people are inside right now. */
  reset(initial = 0) {
    this.count = clamp(initial, 0, this.capacity);
    this.entries = 0;
    this.exits = 0;
    this.ignoredExits = 0;
    this.lastDetails = [];
    this.side.clear();
    this.lastCross.clear();
  }

  setInside(n) {
    this.count = clamp(Math.round(n), 0, this.capacity);
  }

  _apply(kind, id) {
    this.lastDetails.push({ kind, id });
    if (kind === "entry") {
      this.entries += 1;
      this.count = Math.min(this.count + 1, this.capacity);
    } else {
      this.exits += 1;
      if (this.count === 0) this.ignoredExits += 1; // never negative
      else this.count -= 1;
    }
    return kind;
  }

  /** Feed the tracks of ONE frame (coordinates in the displayed picture of width w, height h). Returns events. */
  update(tracks, w, h, nowMs = Date.now()) {
    const horiz = this.orientation === "horizontal";
    const across = horiz ? h : w;
    const along = horiz ? w : h;
    const line = this.linePos * across;
    const hyst = Math.max(6, 0.025 * across);
    const events = [];
    this.lastDetails = [];
    const seen = new Set();
    for (const t of tracks) {
      seen.add(t.id);
      // refPoint: which part of the person must cross the line (horizontal line only): head = top of box, feet = bottom of box
      const a = horiz ? (this.refPoint === "head" && t.y1 !== undefined ? t.y1 : this.refPoint === "feet" && t.y2 !== undefined ? t.y2 : t.cy) : t.cx;
      const z = horiz ? t.cx : t.cy;
      const side = a < line - hyst ? -1 : a > line + hyst ? 1 : 0;
      if (side === 0) continue; // dead zone
      const prev = this.side.get(t.id);
      this.side.set(t.id, side);
      if (prev === undefined || prev === side) continue;
      // the same person cannot cross twice within minGapMs (shaking / flickering near the line)
      const last = this.lastCross.get(t.id);
      if (last !== undefined && nowMs - last < this.minGapMs) continue;
      const isIn = (side > prev) === this.enterIncreasing;
      const before = this.lastDetails.length;
      if (this.mode === "single") {
        events.push(this._apply(isIn ? "entry" : "exit", t.id));
      } else {
        const inEntryHalf = (z < along / 2) !== this.swapDoors;
        if (inEntryHalf && isIn) events.push(this._apply("entry", t.id));
        else if (!inEntryHalf && !isIn) events.push(this._apply("exit", t.id));
      }
      if (this.lastDetails.length > before) this.lastCross.set(t.id, nowMs);
    }
    if (this.side.size > 300) for (const id of [...this.side.keys()]) if (!seen.has(id)) this.side.delete(id);
    return events;
  }

  get percent() {
    return this.capacity ? Math.round((1000 * this.count) / this.capacity) / 10 : 0;
  }
}
