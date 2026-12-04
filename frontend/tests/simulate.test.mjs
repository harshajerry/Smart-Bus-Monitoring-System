import test from "node:test";
import assert from "node:assert/strict";
import { distanceM, pointAlong } from "../src/counter/simulate.js";

const path = [[12.90, 77.60], [12.91, 77.60], [12.91, 77.61]];

test("distance of 0.01 degree of latitude is about 1.1 km", () => {
  assert.ok(Math.abs(distanceM([12.9, 77.6], [12.91, 77.6]) - 1112) < 5);
});

test("starts at the first point and moves along the route", () => {
  const p0 = pointAlong(path, 0);
  assert.equal(p0.lat, 12.90);
  const p1 = pointAlong(path, 556);               // half of the first segment
  assert.ok(Math.abs(p1.lat - 12.905) < 0.0002 && p1.lon === 77.60);
});

test("goes back and forth at the end of the route", () => {
  const total = distanceM(path[0], path[1]) + distanceM(path[1], path[2]);
  const end = pointAlong(path, total);
  assert.ok(Math.abs(end.lat - 12.91) < 1e-9 && Math.abs(end.lon - 77.61) < 1e-9);
  const back = pointAlong(path, total + 500);
  assert.ok(back.lon < 77.61);                     // already coming back
});

test("a route with fewer than two points gives no position", () => {
  assert.equal(pointAlong([[12.9, 77.6]], 10), null);
  assert.equal(pointAlong(null, 10), null);
});
