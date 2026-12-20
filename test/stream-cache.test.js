const test = require("node:test");
const assert = require("node:assert/strict");
const { createStreamCache } = require("../stream-cache");

test("concurrent searches share one load", async () => {
  const cache = createStreamCache();
  let calls = 0;
  const load = async () => { calls++; return [{ url: "https://example.org/video" }]; };
  const [a, b] = await Promise.all([cache("a", load), cache("a", load)]);
  assert.equal(calls, 1);
  assert.deepEqual(a, b);
});

test("a slow search can complete after the response deadline", async () => {
  const cache = createStreamCache({ wait: 5 });
  let release;
  const loading = new Promise(done => { release = done; });
  assert.deepEqual(await cache("a", () => loading), []);
  release([{ url: "https://example.org/video" }]);
  assert.equal((await cache("a", () => [])).length, 1);
});
