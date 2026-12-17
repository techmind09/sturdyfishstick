const cheerio = require("cheerio");
const { UA, SITES, fixUrl, encodeId, makeProxyUrl, fetchPage } = require("./helpers");

const BASE = SITES.bp;

const FEEDS = {
  "Newest Videos": "/videos/newest/",
  "Being Watched": "/videos/sortby/beingwatched/",
  "Top Rated": "/videos/sortby/rating/",
  "Most Viewed": "/videos/sortby/views/"
};

const TAGS = {
  "Black": "/videos/tags/112/black/",
  "Anal": "/videos/tags/448/anal/",
  "Milf": "/videos/tags/79/milf/",
  "Big Ass": "/videos/tags/49/big-ass/",
  "Squirt": "/videos/tags/220/squirt/",
  "BBW": "/videos/tags/92/bbw/",
  "Stepmom": "/videos/tags/181/stepmom/",
  "Massage": "/videos/tags/211/massage/",
  "Parody": "/videos/tags/511/parody/",
  "Yoga": "/videos/tags/192/yoga/",
  "Double Penetration": "/videos/tags/473/double-penetration/"
};

const SITE_LIST = {
  "Big Wet Butts": "/videos/site/65/big-wet-butts/",
  "Baby Got Boobs": "/videos/site/66/baby-got-boobs/",
  "Doctor Adventures": "/videos/site/62/doctor-adventures/",
  "Mommy Got Boobs": "/videos/site/67/mommy-got-boobs/",
  "Big Tits At Work": "/videos/site/71/big-tits-at-work/",
  "Big Tits At School": "/videos/site/75/big-tits-at-school/",
  "Mom in control": "/videos/site/99/mom-in-control/",
  "Cfnm": "/videos/site/98/cfnm/",
  "Brazzers Exxtra": "/videos/site/96/brazzers-exxtra/",
  "Dirty masseur": "/videos/site/94/dirty-masseur/",
  "Zz Series": "/videos/site/92/zz-series/",
  "Hot and mean": "/videos/site/90/hot-and-mean/",
  "Big tits in uniform": "/videos/site/89/big-tits-in-uniform/",
  "Day with pornstar": "/videos/site/87/day-with-pornstar/",
  "Big tits in sports": "/videos/site/83/big-tits-in-sports/",
  "Big butts like it big": "/videos/site/82/big-butts-like-it-big/",
  "Real wife Stories": "/videos/site/81/real-wife-stories/",
  "Teen like it big": "/videos/site/80/teen-like-it-big/",
  "Milfs like it big": "/videos/site/78/milfs-like-it-big/",
  "Pornstar like it big": "/videos/site/77/pornstar-like-it-big/"
};

const catalogs = [
  {
    type: "movie",
    id: "bp_newest",
    name: "BrazzPW • Newest",
    extra: [
      { name: "genre", options: Object.keys(FEEDS), isRequired: false },
      { name: "search", isRequired: false },
      { name: "skip", isRequired: false }
    ]
  },
  { type: "movie", id: "bp_watching", name: "BrazzPW • Being Watched", extra: [{ name: "skip", isRequired: false }] },
  { type: "movie", id: "bp_top", name: "BrazzPW • Top Rated", extra: [{ name: "skip", isRequired: false }] },
  {
    type: "movie",
    id: "bp_sites",
    name: "BrazzPW • Sites",
    extra: [
      { name: "genre", options: Object.keys(SITE_LIST), isRequired: false },
      { name: "skip", isRequired: false }
    ]
  },
  {
    type: "movie",
    id: "bp_tags",
    name: "BrazzPW • Tags",
    extra: [
      { name: "genre", options: Object.keys(TAGS), isRequired: false },
      { name: "skip", isRequired: false }
    ]
  }
];

async function getCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${BASE}/search/?s=${q}` : `${BASE}/search/page/${page}/?s=${q}`;
  } else {
    let path = "/videos/newest/";
    if (catId === "bp_newest") path = FEEDS[extra.genre] || "/videos/newest/";
    else if (catId === "bp_watching") path = "/videos/sortby/beingwatched/";
    else if (catId === "bp_top") path = "/videos/sortby/rating/";
    else if (catId === "bp_sites") path = SITE_LIST[extra.genre] || Object.values(SITE_LIST)[0];
    else if (catId === "bp_tags") path = TAGS[extra.genre] || Object.values(TAGS)[0];
    url = page <= 1 ? `${BASE}${path}` : `${BASE}${path}page/${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("article.loop-video").each((_, el) => {
    const item = $(el);
    const a = item.find("a").first();
    const href = fixUrl(a.attr("href"), BASE);
    if (!href) return;
    const rawHeader = item.find("header.entry-header span").first().text();
    const afterColon = rawHeader.includes(":") ? rawHeader.split(":").slice(1).join(":").trim() : rawHeader.trim();
    const title = afterColon || (a.attr("title") || "").trim() || (item.find("img").first().attr("alt") || "").trim();
    if (!title) return;
    const img = item.find("img").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("src"), BASE);

    metas.push({
      id: encodeId("bp", href),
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
  const title = $("h1.entry-title").first().text().trim();
  if (!title) return null;

  const poster = fixUrl($('meta[itemprop="thumbnailUrl"]').attr("content"), BASE);
  const desc = $("div.video-description p").first().text().trim();
  const tags = $("div.tags-list a").map((_, e) => $(e).text().trim()).get().filter(Boolean);
  const actors = $("div#video-actors a").map((_, e) => $(e).text().trim()).get().filter(Boolean);

  return {
    id,
    type: "movie",
    name: title,
    poster: poster || undefined,
    background: poster || undefined,
    posterShape: "landscape",
    description: desc || undefined,
    genres: [...new Set(tags)],
    cast: [...new Set(actors)]
  };
}

async function getStreams(pageUrl, serverOrigin) {
  const { text: pageHtml } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(pageHtml);
  const playerUrl = fixUrl($('iframe[name="player"]').first().attr("src"), BASE);
  if (!playerUrl) return [];

  const { text: playerText, cookies } = await fetchPage(playerUrl, { referer: `${BASE}/` });

  const subtitles = [];
  const subRe = /file:\s*"([^"]+\.(?:vtt|srt))"/g;
  let sm;
  while ((sm = subRe.exec(playerText)) !== null) {
    const subUrl = fixUrl(sm[1], BASE);
    if (subUrl) subtitles.push({ id: `bp_sub_${subtitles.length}`, url: subUrl, lang: "eng" });
  }

  const m = playerText.match(/src:\s*"([^"]+)"/);
  if (!m || !m[1]) return [];
  let m3u8Url = m[1];
  if (m3u8Url.startsWith("/")) m3u8Url = `${BASE}${m3u8Url}`;
  else if (!m3u8Url.startsWith("http")) {
    m3u8Url = `${playerUrl.slice(0, playerUrl.lastIndexOf("/"))}/${m3u8Url}`;
  }

  return [
    {
      name: "BrazzPW\nHLS ⚡",
      title: "BrazzPW Proxy Stream (HLS)",
      url: makeProxyUrl(serverOrigin, { url: m3u8Url, referer: playerUrl, cookie: cookies }),
      subtitles: subtitles.length ? subtitles : undefined
    },
    {
      name: "BrazzPW\nDirect",
      title: "BrazzPW Direct HLS",
      url: m3u8Url,
      subtitles: subtitles.length ? subtitles : undefined,
      behaviorHints: {
        notWebReady: true,
        proxyHeaders: { request: { Referer: playerUrl, "User-Agent": UA } }
      }
    }
  ];
}

module.exports = {
  prefix: "bp",
  name: "BrazzPW",
  catalogs,
  getCatalog,
  getMeta,
  getStreams
};
