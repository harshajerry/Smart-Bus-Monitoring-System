// Loads a person detector that runs INSIDE the browser (TensorFlow.js + COCO-SSD). Video never leaves the computer.
// The AI libraries are loaded only when the camera page is opened, so the rest of the dashboard stays fast.
let cache = { base: null, promise: null };

export function loadModel(base = "lite_mobilenet_v2") {
  if (cache.base === base && cache.promise) return cache.promise;
  cache.base = base;
  cache.promise = (async () => {
    const tf = await import("@tensorflow/tfjs");
    await tf.ready();
    const cocoSsd = await import("@tensorflow-models/coco-ssd");
    return cocoSsd.load({ base });
  })().catch((e) => { cache = { base: null, promise: null }; throw e; });
  return cache.promise;
}

/** Returns [{x1,y1,x2,y2,score}] for every person found in the video frame. */
export async function detectPeople(model, video, minScore = 0.5) {
  const preds = await model.detect(video, 25);
  return preds
    .filter((p) => p.class === "person" && p.score >= minScore)
    .map((p) => ({ x1: p.bbox[0], y1: p.bbox[1], x2: p.bbox[0] + p.bbox[2], y2: p.bbox[1] + p.bbox[3], score: p.score }));
}
