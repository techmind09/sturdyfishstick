const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

for (const platform of ["mobile", "pc"]) {
  test(platform + " manifests expose separate stream and provider entries", async () => {
    const base = path.join(__dirname, "../nuvio/clients", platform);
    for (const mode of ["streams", "providers"]) {
      const dir = path.join(base, mode);
      const manifest = JSON.parse(fs.readFileSync(path.join(dir, "manifest.json")));
      assert.equal(manifest.scrapers.length, mode === "streams" ? 1 : 5);
      for (const entry of manifest.scrapers) {
        let requested;
        const context = { module: { exports: {} }, fetch: async url => {
          requested = url; return { ok: true, json: async () => ({ streams: [{ url: "https://example.org/video" }] }) };
        } };
        vm.runInNewContext(fs.readFileSync(path.join(dir, entry.filename), "utf8"), context);
        assert.equal((await context.module.exports.getStreams("123")).length, 0);
        assert.equal(requested, undefined);
        const prefix = mode === "streams" ? "fp" : entry.id.split("_").pop();
        assert.equal((await context.module.exports.getStreams(prefix + ":YWJj")).length, 1);
        assert.ok(requested.includes("/stream/movie/" + prefix + "%3AYWJj.json"));
      }
    }
  });
}
