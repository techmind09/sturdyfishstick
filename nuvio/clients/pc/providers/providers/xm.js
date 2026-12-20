var BASE = "https://sturdyfishstick.onrender.com";
function getStreams(tmdbId) {
  var id = String(tmdbId || "").trim();
  var match = /^(fp|bp|wp|td|xm):[A-Za-z0-9_-]+$/.exec(id);
  if (!match || ("xm" && match[1] !== "xm")) return Promise.resolve([]);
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
