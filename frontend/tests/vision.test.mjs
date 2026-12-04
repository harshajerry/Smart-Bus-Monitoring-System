import test from "node:test";
import assert from "node:assert/strict";
import { CentroidTracker, nms } from "../src/vision/tracker.js";
import { DoorCounter } from "../src/vision/doorCounter.js";

const W = 640, H = 480;
const box = (cx, cy, s = 40) => ({ x1: cx - s / 2, y1: cy - s, x2: cx + s / 2, y2: cy + s, score: 0.9 });
const T = (id, cx, cy) => ({ id, cx, cy });
// a person walking through the given positions; time advances 100 ms per frame
function walkY(dc, id, x, ys, t0 = 0) { const ev = []; ys.forEach((y, i) => ev.push(...dc.update([T(id, x, y)], W, H, t0 + i * 100))); return ev; }
function walkX(dc, id, y, xs) { const ev = []; xs.forEach((x, i) => ev.push(...dc.update([T(id, x, y)], W, H, i * 100))); return ev; }

test("single door: moving down = entry, up = exit", () => {
  const dc = new DoorCounter({ capacity: 50 });
  assert.deepEqual(walkY(dc, 1, 300, [100, 200, 230, 250, 300, 380]), ["entry"]);
  assert.equal(dc.count, 1);
  assert.deepEqual(walkY(dc, 1, 300, [300, 250, 200, 120], 1000), ["exit"]);
  assert.equal(dc.count, 0);
});

test("direction is decided by the movement across the line, not by being in the picture", () => {
  const dc = new DoorCounter({ capacity: 50 });
  for (let i = 0; i < 50; i++) dc.update([T(1, 300, 100)], W, H, i * 100);   // standing above the line
  for (let i = 0; i < 50; i++) dc.update([T(2, 300, 400)], W, H, i * 100);   // standing below the line
  assert.equal(dc.entries + dc.exits, 0);
  assert.equal(dc.count, 0);
});

test("a person who stops on the line, or turns around before crossing, is not counted", () => {
  const dc = new DoorCounter({ capacity: 50 });
  assert.deepEqual(walkY(dc, 1, 300, [100, 200, 238, 240, 242, 240, 238, 200, 100]), []);
  assert.equal(dc.count, 0);
});

test("a person who crosses in and then back out is counted in and out (net zero)", () => {
  const dc = new DoorCounter({ capacity: 50 });
  assert.deepEqual(walkY(dc, 1, 300, [100, 380, 100, 380, 100]), ["entry", "exit", "entry", "exit"]);
  assert.equal(dc.count, 0); assert.equal(dc.entries, 2); assert.equal(dc.exits, 2);
});

test("the same crossing is not counted twice while the person stands past the line", () => {
  const dc = new DoorCounter({ capacity: 50 });
  walkY(dc, 1, 300, [100, 380, ...Array(40).fill(390)]);
  assert.equal(dc.entries, 1);
});

test("flickering across the line within the cool-down is counted once", () => {
  const dc = new DoorCounter({ capacity: 50, minGapMs: 600 });
  const ev = [];
  [100, 300, 100, 300, 100, 300].forEach((y, i) => ev.push(...dc.update([T(1, 300, y)], W, H, i * 100)));   // 5 crossings in 500 ms
  assert.equal(ev.length, 1);
  assert.equal(dc.entries, 1);
  assert.deepEqual(walkY(dc, 1, 300, [100], 5000), ["exit"]);                                                // a real exit later still counts
});

test("count never becomes negative and never exceeds capacity", () => {
  const dc = new DoorCounter({ capacity: 50 });
  walkY(dc, 5, 300, [400, 300, 200, 100]);
  assert.equal(dc.count, 0); assert.equal(dc.ignoredExits, 1);
  for (let i = 0; i < 60; i++) walkY(dc, 100 + i, 300, [100, 380], i * 1000);
  assert.equal(dc.count, 50); assert.equal(dc.entries, 60);
});

test("entering direction can be flipped, and a vertical line works", () => {
  assert.deepEqual(walkY(new DoorCounter({ capacity: 50, enterIncreasing: false }), 1, 300, [400, 100]), ["entry"]);
  const dc = new DoorCounter({ capacity: 50, orientation: "vertical" });
  assert.deepEqual(walkX(dc, 1, 200, [100, 250, 400, 560]), ["entry"]);
});

test("two doors: entries count only at the entry door, exits only at the exit door", () => {
  const dc = new DoorCounter({ capacity: 50, initial: 5, mode: "two" });
  assert.deepEqual(walkY(dc, 1, 100, [100, 380]), ["entry"]);
  assert.deepEqual(walkY(dc, 2, 100, [380, 100]), []);
  assert.deepEqual(walkY(dc, 3, 500, [380, 100]), ["exit"]);
  assert.deepEqual(walkY(dc, 4, 500, [100, 380]), []);
  assert.equal(dc.count, 5);
  assert.deepEqual(walkY(new DoorCounter({ capacity: 50, mode: "two", swapDoors: true }), 1, 500, [100, 380]), ["entry"]);
});

test("head point crosses before the body centre for a person close to the camera", () => {
  const mk = (top) => ({ id: 1, cx: 300, cy: top + 300, y1: top, y2: top + 600 });
  const head = new DoorCounter({ capacity: 50, refPoint: "head" }), centre = new DoorCounter({ capacity: 50, refPoint: "center" });
  const eh = [], ec = [];
  [-20, 40, 120, 200, 260, 280].forEach((top, i) => { eh.push(...head.update([mk(top)], W, H, i * 100)); ec.push(...centre.update([mk(top)], W, H, i * 100)); });
  assert.deepEqual(eh, ["entry"]); assert.deepEqual(ec, []);
});

test("lastDetails tells WHICH tracked person crossed", () => {
  const dc = new DoorCounter({ capacity: 50 });
  dc.update([T(7, 300, 100), T(8, 100, 100)], W, H, 0);
  dc.update([T(7, 300, 380), T(8, 100, 110)], W, H, 100);
  assert.deepEqual(dc.lastDetails, [{ kind: "entry", id: 7 }]);
});

test("tracker keeps the same ID while a person moves and gives a new ID to a new person", () => {
  const tr = new CentroidTracker();
  const a = tr.update([box(100, 100)], 120, 0)[0].id;
  const b = tr.update([box(110, 120)], 120, 100)[0].id;
  const out = tr.update([box(120, 140), box(500, 300)], 120, 200);
  assert.equal(a, b);
  assert.equal(new Set(out.map((t) => t.id)).size, 2);
  assert.ok(out.some((t) => t.id === a));
});

test("a person who leaves the picture for a moment keeps the ID; after the time limit the ID is forgotten", () => {
  const tr = new CentroidTracker({ maxMissingMs: 2000 });
  const id = tr.update([box(100, 100)], 120, 0)[0].id;
  tr.update([], 120, 500);
  tr.update([], 120, 1500);
  assert.equal(tr.update([box(105, 105)], 120, 1900)[0].id, id);           // back after 1.9 s: same person
  tr.update([], 120, 2500);
  tr.update([], 120, 4500);                                               // missing for 2.6 s: forgotten
  assert.notEqual(tr.update([box(105, 105)], 120, 4600)[0].id, id);
});

test("duplicate boxes on one person are merged", () => {
  assert.equal(nms([box(100, 100), { ...box(102, 101), score: 0.6 }, box(400, 300)]).length, 2);
});

test("tracker + counter: one person walking in is counted once, with the tracked ID", () => {
  const tr = new CentroidTracker(), dc = new DoorCounter({ capacity: 50 });
  const seen = [];
  for (let y = 80, t = 0; y <= 400; y += 20, t += 100) { dc.update(tr.update([box(300, y)], 120, t), W, H, t); seen.push(...dc.lastDetails); }
  assert.deepEqual(seen, [{ kind: "entry", id: 1 }]);
});
