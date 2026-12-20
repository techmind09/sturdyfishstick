const fs = require("node:fs");
const path = require("node:path");
const sources = [
  ["fp", "FullPorn"], ["bp", "BrazzPW"], ["wp", "WatchPorn"],
  ["td", "Taboodaddy"], ["xm", "XMoviesForYou"]
];
const origin = "https://sturdyfishstick.onrender.com";
const version = "2.3.0";
function write(file, contents) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, contents);
}
function plugin(prefix) {
  return `var BASE = "${origin}";
function getStreams(tmdbId) {
  var id = String(tmdbId || "").trim();
  var match = /^(fp|bp|wp|td|xm):[A-Za-z0-9_-]+$/.exec(id);
  if (!match || (${JSON.stringify(prefix)} && match[1] !== ${JSON.stringify(prefix)})) return Promise.resolve([]);
  var url = BASE + "/stream/movie/" + encodeURIComponent(id) + ".json";
  function request() {
    return fetch(url, { headers: { Accept: "application/json" } }).then(function(r) {
      return r.ok ? r.json() : { streams: [] };
    }).then(function(body) { return body && Array.isArray(body.streams) ? body.streams : []; })
      .catch(function() { return []; });
  }
  return request().then(function(streams) {
    if (streams.length || typeof setTimeout !== "function") return streams;
    return new Promise(function(done) { setTimeout(done, 1500); }).then(request);
  });
}
if (typeof module !== "undefined" && module.exports) module.exports = { getStreams: getStreams };
else if (typeof global !== "undefined") global.getStreams = getStreams;
`;
}
for (const platform of ["mobile", "pc"]) {
  for (const mode of ["streams", "providers"]) {
    const dir = path.join(__dirname, "clients", platform, mode);
    const entries = mode === "streams" ? [["streams", "SturdyFishstick Streams", ""]] :
      sources.map(([id, name]) => [id, name, id]);
    const scrapers = entries.map(([id, name, prefix]) => {
      const filename = "providers/" + id + ".js";
      write(path.join(dir, filename), plugin(prefix));
      return { id: "sturdyfishstick_" + id, name, description: name + " via SturdyFishstick",
        version, author: "techmind09", supportedTypes: ["movie"], filename,
        enabled: true, formats: ["mp4", "m3u8"] };
    });
    write(path.join(dir, "manifest.json"), JSON.stringify({
      name: mode === "streams" ? "SturdyFishstick Streams" : "SturdyFishstick Providers",
      version, description: "18+ sources for SturdyFishstick catalog IDs", scrapers
    }, null, 2) + "\n");
  }
}
