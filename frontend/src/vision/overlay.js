// Draws the door line(s), tracked people (box + ID + red dot) and the counters on top of the video frame.
export function drawOverlay(ctx, w, h, s, tracks, counter) {
  const lw = Math.max(2, w / 320), fs = Math.max(13, Math.round(w / 50));
  ctx.lineWidth = lw; ctx.font = `bold ${fs}px sans-serif`; ctx.textBaseline = "top";
  const horiz = s.orientation === "horizontal";
  const pos = s.linePos * (horiz ? h : w);
  const label = (t, x, y, color) => {
    ctx.fillStyle = "#000a"; const m = ctx.measureText(t).width; ctx.fillRect(x - 3, y - 2, m + 6, fs + 4);
    ctx.fillStyle = color; ctx.fillText(t, x, y);
  };
  ctx.strokeStyle = "#18e07a"; ctx.beginPath();
  if (horiz) { ctx.moveTo(0, pos); ctx.lineTo(w, pos); } else { ctx.moveTo(pos, 0); ctx.lineTo(pos, h); }
  ctx.stroke();
  const inDir = horiz ? (s.enterIncreasing ? "down" : "up") : (s.enterIncreasing ? "right" : "left");
  if (s.mode === "two") {
    ctx.save(); ctx.setLineDash([10, 8]); ctx.strokeStyle = "#ffffffaa"; ctx.beginPath();
    if (horiz) { ctx.moveTo(w / 2, 0); ctx.lineTo(w / 2, h); } else { ctx.moveTo(0, h / 2); ctx.lineTo(w, h / 2); }
    ctx.stroke(); ctx.restore();
    const first = s.swapDoors ? "EXIT DOOR" : "ENTRY DOOR", second = s.swapDoors ? "ENTRY DOOR" : "EXIT DOOR";
    const col = (t) => (t.startsWith("ENTRY") ? "#18e07a" : "#ffb020");
    if (horiz) { label(first, 8, pos + 6, col(first)); label(second, w / 2 + 8, pos + 6, col(second)); }
    else { label(first, pos + 8, 8, col(first)); label(second, pos + 8, h / 2 + 8, col(second)); }
  } else {
    label(`DOOR LINE  (enter = move ${inDir})`, 8, horiz ? Math.max(pos - fs - 8, 4) : 8, "#18e07a");
  }
  const insideSide = s.enterIncreasing ? 1 : -1;
  for (const t of tracks) {
    const sd = counter.side.get(t.id);
    const color = sd === undefined ? "#ffb020" : sd === insideSide ? "#18e07a" : "#4da3ff";   // green = inside side, blue = outside side
    ctx.strokeStyle = color; ctx.strokeRect(t.x1, t.y1, t.x2 - t.x1, t.y2 - t.y1);
    const ry = horiz ? (s.refPoint === "head" ? t.y1 : s.refPoint === "feet" ? t.y2 : t.cy) : t.cy;   // the red dot is the point that must cross the line
    ctx.fillStyle = "#ff3b30"; ctx.beginPath(); ctx.arc(t.cx, Math.min(Math.max(ry, 0), h), Math.max(5, w / 130), 0, 7); ctx.fill();
    label(`Person ${t.id}`, t.x1, Math.max(0, t.y1 - fs - 6), color);
  }
  label(`Visible: ${tracks.length}   Inside: ${counter.count}/${counter.capacity}`, 8, h - fs - 10, "#ffffff");
}
