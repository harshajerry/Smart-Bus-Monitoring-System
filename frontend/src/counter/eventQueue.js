// Queue of passenger events (ENTRY / EXIT) that are not yet confirmed by the backend.
//  - every event has its own eventId, so sending it again can never count it twice (the backend stores each eventId once);
//  - network problems / server errors: the event stays in the queue and is retried later (also after a browser refresh);
//  - the backend refusing an event (validation / unknown bus): the event is dropped and reported, so it cannot block the queue.
export class EventQueue {
  constructor({ storage = null, key = "smartbus.pending", send, onResult, onDropped, maxSize = 500 }) {
    this.storage = storage;
    this.key = key;
    this.send = send;           // async (busId, event) => result ; rejects with an Error that has .status (0 = no connection)
    this.onResult = onResult;   // (busId, event, result) => void
    this.onDropped = onDropped; // (busId, event, error) => void
    this.maxSize = maxSize;
    this.items = [];
    this.busy = false;
    this._load();
  }

  _load() {
    try { const raw = this.storage?.getItem(this.key); if (raw) this.items = JSON.parse(raw); } catch { this.items = []; }
  }

  _save() {
    try { this.storage?.setItem(this.key, JSON.stringify(this.items)); } catch { /* storage full or blocked */ }
  }

  get size() { return this.items.length; }

  add(busId, event) {
    if (this.items.some((i) => i.event.eventId === event.eventId)) return;
    this.items.push({ busId, event });
    if (this.items.length > this.maxSize) this.items.shift();
    this._save();
  }

  /** Sends the waiting events one by one, oldest first. Stops at the first connection problem. */
  async flush() {
    if (this.busy) return;
    this.busy = true;
    try {
      while (this.items.length) {
        const { busId, event } = this.items[0];
        try {
          const result = await this.send(busId, event);
          this.items.shift();
          this._save();
          this.onResult?.(busId, event, result);
        } catch (e) {
          const retry = e.status === 0 || e.status === undefined || e.status === 429 || e.status >= 500;
          if (retry) return;
          this.items.shift();
          this._save();
          this.onDropped?.(busId, event, e);
        }
      }
    } finally {
      this.busy = false;
    }
  }
}
