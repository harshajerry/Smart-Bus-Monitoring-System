import test from "node:test";
import assert from "node:assert/strict";
import { EventQueue } from "../src/counter/eventQueue.js";

const memory = () => { const m = new Map(); return { getItem: (k) => m.get(k) ?? null, setItem: (k, v) => m.set(k, v) }; };
const err = (status) => Object.assign(new Error("x"), { status });
const ev = (id) => ({ eventId: id, type: "ENTRY", trackId: 1, confidence: 0.9 });

test("events are sent in order and removed once confirmed", async () => {
  const sent = [];
  const q = new EventQueue({ storage: memory(), send: async (bus, e) => { sent.push(e.eventId); return { accepted: true }; } });
  q.add("BUS001", ev("a")); q.add("BUS001", ev("b"));
  await q.flush();
  assert.deepEqual(sent, ["a", "b"]);
  assert.equal(q.size, 0);
});

test("the same event added twice is queued once", async () => {
  const q = new EventQueue({ storage: memory(), send: async () => ({}) });
  q.add("BUS001", ev("a")); q.add("BUS001", ev("a"));
  assert.equal(q.size, 1);
});

test("network failure keeps the events and a later retry sends them with the SAME eventId", async () => {
  let online = false; const sent = [];
  const q = new EventQueue({ storage: memory(), send: async (bus, e) => { if (!online) throw err(0); sent.push(e.eventId); return {}; } });
  q.add("BUS001", ev("a")); q.add("BUS001", ev("b"));
  await q.flush();
  assert.equal(q.size, 2); assert.deepEqual(sent, []);
  online = true;
  await q.flush();
  assert.deepEqual(sent, ["a", "b"]); assert.equal(q.size, 0);
});

test("server errors (500) and rate limits (429) are retried; rejected events (422) are dropped and reported", async () => {
  const dropped = []; let mode = 500; const sent = [];
  const q = new EventQueue({ storage: memory(), send: async (bus, e) => { if (e.eventId === "bad") throw err(422); if (mode) throw err(mode); sent.push(e.eventId); return {}; }, onDropped: (b, e, er) => dropped.push([e.eventId, er.status]) });
  q.add("BUS001", ev("a"));
  await q.flush(); assert.equal(q.size, 1);
  mode = 429; await q.flush(); assert.equal(q.size, 1);
  mode = 0; q.add("BUS001", ev("bad")); q.add("BUS001", ev("c"));
  await q.flush();
  assert.deepEqual(sent, ["a", "c"]); assert.deepEqual(dropped, [["bad", 422]]); assert.equal(q.size, 0);
});

test("waiting events survive a browser refresh", async () => {
  const storage = memory();
  const q1 = new EventQueue({ storage, send: async () => { throw err(0); } });
  q1.add("BUS001", ev("a")); await q1.flush();
  const sent = [];
  const q2 = new EventQueue({ storage, send: async (b, e) => { sent.push(e.eventId); return {}; } });
  assert.equal(q2.size, 1);
  await q2.flush();
  assert.deepEqual(sent, ["a"]);
});

test("two flushes at the same time do not send an event twice", async () => {
  const sent = [];
  const q = new EventQueue({ storage: memory(), send: async (b, e) => { await new Promise((r) => setTimeout(r, 20)); sent.push(e.eventId); return {}; } });
  q.add("BUS001", ev("a"));
  await Promise.all([q.flush(), q.flush()]);
  assert.deepEqual(sent, ["a"]);
});
