import test from "node:test";
import assert from "node:assert/strict";
import { classify, STATUS } from "../src/occupancy.js";

test("categories for a bus of 50: Free 0-12, Less Crowded 13-25, Medium 26-37, Full 38-50", () => {
  const expect = { 0: "free", 12: "free", 13: "less", 25: "less", 26: "medium", 37: "medium", 38: "full", 50: "full" };
  for (const [n, s] of Object.entries(expect)) assert.equal(classify(+n, 50), s, `${n} passengers`);
});

test("every passenger count from 0 to 50 falls in exactly one category, in order", () => {
  const order = ["free", "less", "medium", "full"];
  let last = 0;
  for (let n = 0; n <= 50; n++) { const i = order.indexOf(classify(n, 50)); assert.ok(i >= last); last = i; }
});

test("labels shown to users", () => {
  assert.equal(STATUS.less.label, "Less Crowded");
  assert.equal(classify(1, 0), "unknown");
});
