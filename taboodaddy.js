const cheerio = require("cheerio");
const { SITES, fixUrl, encodeId, makeProxyUrl, fetchPage } = require("./helpers");

const BASE = SITES.td;

const CATEGORIES = {
  "Latest": "/",
  "Anal Mom": "/category/analmom/",
  "Brazzers": "/category/brazzers/",
  "BangBros": "/category/bangbros/",
  "BDSM": "/category/bdsm/",
  "Best": "/category/best/",
  "Brother Sister Porn": "/category/brother-sister-porn/",
  "Big Ass": "/category/big-ass/",
  "Big Dick": "/category/big-dick/",
  "Blacked": "/category/blacked/",
  "Christmas": "/category/christmas/",
  "Deep Throat": "/category/deep-throat/",
  "Deeper": "/category/deeper/",
  "Digital Playground": "/category/digital-playground/",
  "FamilyStrokes": "/category/familystrokes/",
  "Incent": "/category/incent/",
  "Milf": "/category/milf/",
  "Missax": "/category/missax/",
  "Mom Son Porn": "/category/mom-son-porn/",
  "MommysBoy": "/category/mommysboy/",
  "Pure Taboo": "/category/puretaboo/",
  "Realitykings": "/category/realitykings/",
  "Taboo": "/category/taboo/"
};

const catalogs = [
  {
    type: "movie",
    id: "td_latest",
    name: "Taboodaddy • Latest",
    extra: [
      { name: "search", isRequired: false },
      { name: "skip", isRequired: false }
    ]
  },
  {
    type: "movie",
    id: "td_categories",
    name: "Taboodaddy • Categories",
    extra: [
      { name: "genre", options: Object.keys(CATEGORIES), isRequired: false },
      { name: "skip", isRequired: false }
    ]
  }
];

function decodePlayerTag(qRaw) {
  try {
    let q = decodeURIComponent(qRaw).replace(/ /g, "+").replace(/-/g, "+").replace(/_/g, "/").replace(/=+$/, "");
    q += "=".repeat((4 - (q.length % 4)) % 4);
    const text = Buffer.from(q, "base64").toString("utf8");
    const tag = decodeURIComponent(text);
    const m = tag.match(/src=["']([^"']+\.(?:m3u8|mp4)[^"']*)["']/i);
    return m ? m[1].replace(/&amp;/g, "&") : null;
  } catch {
    return null;
  }
}

function isAdHost(url) {
  const u = url.toLowerCase();
  return [
    "doubleclick", "googlesyndication", "google-analytics", "googletagmanager",
    "exoclick", "juicyads", "popads", "onclickads", "adsco.re", "magsrv",
    "gammacdn.com/500x281", "cloudflareinsights", "facebook.net", "twitter.com/i/ads"
  ].some((h) => u.includes(h));
}

async function getCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${BASE}/?s=${q}` : `${BASE}/page/${page}/?s=${q}`;
  } else {
    const path = catId === "td_categories" ? CATEGORIES[extra.genre] || "/" : "/";
    const base = `${BASE}${path}`;
    url = page <= 1 ? base : `${base}page/${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const metas = [];
  const seen = new Set();

  $("div.video-block, div.thumb-block, article.loop-video").each((_, el) => {
    const item = $(el);
    const a = item.find("a.thumb[href], a[href]").first();
    const href = fixUrl(a.attr("href"), BASE);
    if (!href || seen.has(href)) return;
    if (/\/(category|page|tag)\/|\?s=|\/feed/i.test(href)) return;

    const title =
      item.find(".title, h2, h3, .entry-title").first().text().trim() ||
      (a.attr("title") || "").trim() ||
      (item.find("img[alt]").first().attr("alt") || "").trim();
    if (!title) return;

    const img = item.find("img[data-src], img[src], img[data-lazy-src]").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("data-lazy-src") || img.attr("src"), BASE);

    seen.add(href);
    metas.push({
      id: encodeId("td", href),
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
  const title = $("h1").first().text().trim() || ($('meta[property="og:title"]').attr("content") || "").trim() || "Video";
  const poster = fixUrl(
    $('meta[itemprop="thumbnailUrl"]').attr("content") || $('meta[property="og:image"]').attr("content"),
    BASE
  );
  const desc =
    ($('meta[itemprop="description"]').attr("content") || "").trim() ||
    $('[class*="description"]').first().text().trim() ||
    ($('meta[name="description"]').attr("content") || "").trim();
  const tags = $('a[rel="tag"], a[href*="/tag/"], [class*="categor"] a')
    .map((_, e) => $(e).text().trim())
    .get()
    .filter((t) => t && t.length < 40);

  return {
    id,
    type: "movie",
    name: title,
    poster: poster || undefined,
    background: poster || undefined,
    posterShape: "landscape",
    description: desc || undefined,
    genres: [...new Set(tags)].slice(0, 12)
  };
}

async function getStreams(pageUrl, serverOrigin) {
  const { text } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const links = new Set();

  const contentUrl = ($('meta[itemprop="contentUrl"]').attr("content") || "").replace(/&amp;/g, "&").trim();
  if (contentUrl.startsWith("http") && !isAdHost(contentUrl)) links.add(contentUrl);

  $("iframe[src]").each((_, el) => {
    const src = ($(el).attr("src") || "").replace(/&amp;/g, "&");
    const m = src.match(/[?&]q=([^&]+)/);
    if (m) {
      const dec = decodePlayerTag(m[1]);
      if (dec && dec.startsWith("http") && !isAdHost(dec)) links.add(dec);
    }
  });

  const re = /https?:\/\/[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*/g;
  let mm;
  while ((mm = re.exec(text)) !== null) {
    const u = mm[0].replace(/&amp;/g, "&");
    if (!isAdHost(u)) links.add(u);
  }

  const streams = [];
  let idx = 0;
  for (const url of links) {
    idx++;
    streams.push({
      name: `Taboodaddy\nHLS ${idx}`,
      title: `Taboodaddy Direct (${idx})`,
      url
    });
    streams.push({
      name: `Taboodaddy\nProxy ${idx} ⚡`,
      title: `Taboodaddy Proxy (${idx})`,
      url: makeProxyUrl(serverOrigin, { url, referer: `${BASE}/`, origin: BASE })
    });
  }
  return streams;
}

module.exports = {
  prefix: "td",
  name: "Taboodaddy",
  catalogs,
  getCatalog,
  getMeta,
  getStreams
};
