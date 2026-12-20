// Share concurrent requests and retain successful results briefly.
function createStreamCache({ ttl = 45000, emptyTtl = 5000, wait = 14000, max = 200 } = {}) {
  const entries = new Map();
  return async function get(key, load) {
    let entry = entries.get(key);
    if (!entry || entry.until <= Date.now()) {
      if (entries.size >= max) entries.delete(entries.keys().next().value);
      entry = { until: Date.now() + 60000 };
      entry.promise = Promise.resolve().then(load).then(value => {
        const streams = Array.isArray(value) ? value : [];
        entry.until = Date.now() + (streams.length ? ttl : emptyTtl);
        return streams;
      }).catch(() => {
        entry.until = Date.now() + emptyTtl;
        return [];
      });
      entries.set(key, entry);
    }
    let timer;
    try {
      return await Promise.race([entry.promise, new Promise(done => {
        timer = setTimeout(() => done([]), wait);
      })]);
    } finally { clearTimeout(timer); }
  };
}
module.exports = { createStreamCache };
