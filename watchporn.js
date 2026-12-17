const cheerio = require("cheerio");
const {
  SITES,
  fixUrl,
  encodeId,
  makeProxyUrl,
  fetchPage,
  qualityScore,
  extractKtPlayerSlots
} = require("./helpers");

const BASE = SITES.wp;

const STUDIOS = {
  "PrimalFetish": "/categories/primalfetish/",
  "BrazzersExxtra": "/categories/brazzersexxtra/",
  "JulesJordan": "/categories/julesjordan/",
  "TabooHeat": "/categories/tabooheat/",
  "OutOfTheFamily": "/categories/outofthefamily/",
  "MissaX": "/categories/missax/",
  "BlackedRaw": "/categories/blackedraw/",
  "Vixen": "/categories/vixen/",
  "RKPrime": "/categories/rkprime/",
  "PureTaboo": "/categories/puretaboo/",
  "Deeper": "/categories/deeper/",
  "Tushy": "/categories/tushy/",
  "Blacked": "/categories/blacked/",
  "BangBus": "/categories/bangbus/"
};

const catalogs = [
  {
    type: "movie",
    id: "wp_top",
    name: "WatchPorn • Top Rated",
    extra: [
      { name: "search", isRequired: false },
      { name: "skip", isRequired: false }
    ]
  },
  { type: "movie", id: "wp_popular", name: "WatchPorn • Most Popular", extra: [{ name: "skip", isRequired: false }] },
  {
    type: "movie",
    id: "wp_studios",
    name: "WatchPorn • Studios",
    extra: [
      { name: "genre", options: Object.keys(STUDIOS), isRequired: false },
      { name: "skip", isRequired: false }
    ]
  }
];

async function extractRaw(pageUrl) {
  const { text, cookies } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const slots = extractKtPlayerSlots(text).sort((a, b) => qualityScore(b.label) - qualityScore(a.label));

  const subtitles = [];
  const subRe = /file:\s*"([^"]+\.(?:vtt|srt))"/g;
  let sm;
  while ((sm = subRe.exec(text)) !== null) {
    const subUrl = fixUrl(sm[1], BASE);
    if (subUrl) subtitles.push({ id: `wp_sub_${subtitles.length}`, url: subUrl, lang: "eng" });
  }

  const seen = new Set();
  const uniqueSlots = slots.filter((s) => {
    if (seen.has(s.url)) return false;
    seen.add(s.url);
    return true;
  });

  return { slots: uniqueSlots, cookies, subtitles };
}

async function getCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    url = `${BASE}/search/?q=${encodeURIComponent(extra.search.trim())}&from_videos=${page}`;
  } else {
    let path = "/top-rated/";
    if (catId === "wp_top") path = "/top-rated/";
    else if (catId === "wp_popular") path = "/most-popular/";
    else if (catId === "wp_studios") path = STUDIOS[extra.genre] || Object.values(STUDIOS)[0];
    url = page <= 1 ? `${BASE}${path}` : `${BASE}${path}${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("div.wp-card").each((_, el) => {
    const item = $(el);
    const a = item.find("a.wp-card__link").first();
    const title = (a.attr("title") || "").trim();
    const href = fixUrl(a.attr("href"), BASE);
    if (!title || !href) return;
    const img = item.find("img.thumb").first();
    const poster = fixUrl(img.attr("data-webp") || img.attr("data-src") || img.attr("src"), BASE);

    metas.push({
      id: encodeId("wp", href),
      type: "movie",
      name: title,
      poster: poster || undefined,
      posterShape: "landscape"
    });
  });
  return metas;
}

async function getMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const title = $("h1.wp-vi__title").first().text().trim();
  if (!title) return null;

  const poster = fixUrl($('meta[property="og:image"]').attr("content"), BASE);
  const tags = $("div.wp-chips a, div.wp-tags a").map((_, e) => $(e).text().trim()).get().filter(Boolean);
  const actors = $("div.wp-castrow a.wp-cast span.wp-cast__n").map((_, e) => $(e).text().trim()).get().filter(Boolean);

  return {
    id,
    type: "movie",
    name: title,
    poster: poster || undefined,
    background: poster || undefined,
    posterShape: "landscape",
    genres: [...new Set(tags)],
    cast: [...new Set(actors)]
  };
}

async function getStreams(pageUrl, serverOrigin) {
  const { slots, cookies, subtitles } = await extractRaw(pageUrl);
  return slots.map((slot) => ({
    name: `WatchPorn\n${slot.label} ⚡`,
    title: `WatchPorn Proxy (${slot.label}) • Anti-410`,
    url: makeProxyUrl(serverOrigin, {
      url: slot.url,
      referer: pageUrl,
      cookie: cookies,
      srcId: "wp",
      page: pageUrl,
      lbl: slot.label
    }),
    subtitles: subtitles.length ? subtitles : undefined
  }));
}

module.exports = {
  prefix: "wp",
  name: "WatchPorn",
  catalogs,
  getCatalog,
  getMeta,
  getStreams,
  extractRaw
};
