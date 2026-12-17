const cheerio = require("cheerio");
const { SITES, fixUrl, encodeId, makeProxyUrl, fetchPage } = require("./helpers");

const BASE = SITES.xm;

const STUDIOS = {
  "AssParade": "/studio/assparade",
  "BangBus": "/studio/bangbus",
  "BJRaw": "/studio/bjraw",
  "Blacked": "/studio/blacked",
  "BlackedRaw": "/studio/blackedraw",
  "BlacksOnBlondes": "/studio/blacksonblondes",
  "BrazzersExxtra": "/studio/brazzersexxtra",
  "CherryPimps": "/studio/cherrypimps",
  "DadCrush": "/studio/dadcrush",
  "DeepLush": "/studio/deeplush",
  "Deeper": "/studio/deeper",
  "DevilsFilm": "/studio/devilsfilm",
  "DickDrainers": "/studio/dickdrainers",
  "DirtyAuditions": "/studio/dirtyauditions",
  "DorcelClub": "/studio/dorcelclub",
  "ElegantAngel": "/studio/elegantangel",
  "EvilAngel": "/studio/evilangel",
  "FamilyStrokes": "/studio/familystrokes",
  "GangbangCreampie": "/studio/gangbangcreampie",
  "GirlsWay": "/studio/girlsway",
  "HotwifeXXX": "/studio/hotwifexxx",
  "HussiePass": "/studio/hussiepass",
  "Hustler": "/studio/hustler",
  "JapanHDV": "/studio/japanhdv",
  "JaysPOV": "/studio/jayspov",
  "JulesJordan": "/studio/julesjordan",
  "LoveHerFeet": "/studio/loveherfeet",
  "MyLifeInMiami": "/studio/mylifeinmiami",
  "MyPervyFamily": "/studio/mypervyfamily",
  "MySistersHotFriend": "/studio/mysistershotfriend",
  "NewSensations": "/studio/newsensations",
  "PenthouseGold": "/studio/penthousegold",
  "PervMom": "/studio/pervmom",
  "PornDudeCasting": "/studio/porndudecasting",
  "PornWorld": "/studio/pornworld",
  "Private": "/studio/private",
  "PureTaboo": "/studio/puretaboo",
  "RoccoSiffredi": "/studio/roccosiffredi",
  "SeeHimFuck": "/studio/seehimfuck",
  "SexMex": "/studio/sexmex",
  "Shoplyfter": "/studio/shoplyfter",
  "SisLovesMe": "/studio/sislovesme",
  "SpankMonster": "/studio/spankmonster",
  "SweetSinner": "/studio/sweetsinner",
  "TabooHeat": "/studio/tabooheat",
  "TeamSkeetSelects": "/studio/teamskeetselects",
  "TeenFidelity": "/studio/teenfidelity",
  "Throated": "/studio/throated",
  "TouchMyWife": "/studio/touchmywife",
  "Tushy": "/studio/tushy",
  "TushyRaw": "/studio/tushyraw",
  "Vixen": "/studio/vixen",
  "Wicked": "/studio/wicked"
};

const catalogs = [
  {
    type: "movie",
    id: "xm_blacked",
    name: "XMovies • Blacked",
    extra: [
      { name: "search", isRequired: false },
      { name: "skip", isRequired: false }
    ]
  },
  { type: "movie", id: "xm_brazzers", name: "XMovies • BrazzersExxtra", extra: [{ name: "skip", isRequired: false }] },
  { type: "movie", id: "xm_deeper", name: "XMovies • Deeper", extra: [{ name: "skip", isRequired: false }] },
  {
    type: "movie",
    id: "xm_studios",
    name: "XMovies • Studios",
    extra: [
      { name: "genre", options: Object.keys(STUDIOS), isRequired: false },
      { name: "skip", isRequired: false }
    ]
  }
];

function unpackJs(html) {
  const m = html.match(
    /eval\(function\(p,a,c,k,e,[dr]\)\{[\s\S]*?\}\('([\s\S]*?)',(\d+),(\d+),'([\s\S]*?)'\.split\('\|'\)/
  );
  if (!m) return null;
  let [, p, a, c, k] = m;
  a = parseInt(a, 10);
  c = parseInt(c, 10);
  const dict = k.split("|");
  const encode = (num) => {
    const chars = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    if (num < a) return chars[num] || num.toString(36);
    return encode(Math.floor(num / a)) + (chars[num % a] || (num % a).toString(36));
  };
  while (c--) {
    if (dict[c]) {
      p = p.replace(new RegExp(`\\b${encode(c)}\\b`, "g"), dict[c]);
    }
  }
  return p;
}

async function extractStreamtape(embedUrl) {
  const { text } = await fetchPage(embedUrl, { referer: BASE, timeout: 10000 });
  const m =
    text.match(
      /id=['"](?:no)?robotlink['"][^>]*>([^<]+)<\/div>[\s\S]*?innerHTML\s*=\s*['"]([^'"]+)['"]\s*\+\s*\(['"]([^'"]+)['"]\)\.substring\((\d+)\)(?:\.substring\((\d+)\))?/i
    ) ||
    text.match(
      /innerHTML\s*=\s*['"]([^'"]+)['"]\s*\+\s*\(['"]([^'"]+)['"]\)\.substring\((\d+)\)(?:\.substring\((\d+)\))?/i
    );

  if (!m) return null;
  let part1, part2, sub1, sub2;
  if (m.length === 6) {
    [, , part1, part2, sub1, sub2] = m;
  } else {
    [, part1, part2, sub1, sub2] = m;
  }
  let tail = part2.substring(parseInt(sub1, 10));
  if (sub2) tail = tail.substring(parseInt(sub2, 10));
  return { name: "Streamtape", url: `https:${part1}${tail}&stream=1`, referer: embedUrl };
}

async function extractMixdrop(embedUrl) {
  const cleanUrl = embedUrl.replace("/f/", "/e/");
  const { text } = await fetchPage(cleanUrl, { referer: BASE, timeout: 10000 });
  const unpacked = unpackJs(text) || text;
  const m = unpacked.match(/MDCore\.wurl\s*=\s*["']([^"']+)["']/);
  if (!m) return null;
  const url = m[1].startsWith("//") ? `https:${m[1]}` : m[1];
  return { name: "Mixdrop", url, referer: cleanUrl };
}

async function extractDood(embedUrl) {
  const u = new URL(embedUrl);
  const { text } = await fetchPage(embedUrl, { referer: BASE, timeout: 10000 });
  const md5Match = text.match(/\/pass_md5\/[^'"\s]+/);
  const tokenMatch = text.match(/token=([a-zA-Z0-9]+)/);
  if (!md5Match) return null;
  const passUrl = `${u.origin}${md5Match[0]}`;
  const { text: baseStream } = await fetchPage(passUrl, { referer: embedUrl, timeout: 10000 });
  if (!baseStream || !baseStream.startsWith("http")) return null;
  const rand = Math.random().toString(36).slice(2, 12);
  const token = tokenMatch ? tokenMatch[1] : md5Match[0].split("/").pop();
  return {
    name: "DoodStream",
    url: `${baseStream.trim()}${rand}?token=${token}&expiry=${Date.now()}`,
    referer: `${u.origin}/`
  };
}

async function extractBigWarp(embedUrl) {
  const { text } = await fetchPage(embedUrl, { referer: BASE, timeout: 10000 });
  const unpacked = unpackJs(text) || text;
  const m = unpacked.match(/file\s*:\s*["'](https?:\/\/[^"']+\.(?:mp4|m3u8)[^"']*)["']/i);
  if (!m) return null;
  return { name: "BigWarp", url: m[1], referer: embedUrl };
}

async function getCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${BASE}/search?q=${q}` : `${BASE}/search?q=${q}&page=${page}`;
  } else {
    let path = "/studio/blacked";
    if (catId === "xm_blacked") path = "/studio/blacked";
    else if (catId === "xm_brazzers") path = "/studio/brazzersexxtra";
    else if (catId === "xm_deeper") path = "/studio/deeper";
    else if (catId === "xm_studios") path = STUDIOS[extra.genre] || Object.values(STUDIOS)[0];
    url = page <= 1 ? `${BASE}${path}` : `${BASE}${path}?page=${page}`;
  }

  const { text } = await fetchPage(url, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("a.group.flex.flex-col").each((_, el) => {
    const item = $(el);
    const rawTitle = item.find("h3").first().text().trim();
    if (!rawTitle) return;
    const title = rawTitle.replace(/\[.*?\]/g, "").trim();
    const href = fixUrl(item.attr("href"), BASE);
    if (!href) return;
    const poster = fixUrl(item.find("img").first().attr("src"), BASE);

    metas.push({
      id: encodeId("xm", href),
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
  const title = $("h1").first().text().trim();
  if (!title) return null;

  const poster = fixUrl(
    $("#player img").first().attr("src") || $('meta[property="og:image"]').attr("content"),
    BASE
  );
  const desc = $("div.prose p").first().text().trim();
  const tags = $('a[href*="/category/"], a[href*="/studio/"]')
    .map((_, e) => $(e).text().replace(/category|studio/gi, "").trim())
    .get()
    .filter(Boolean);
  const actors = $('a[href*="/pornstar/"]').map((_, e) => $(e).text().trim()).get().filter(Boolean);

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
  const { text } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(text);

  const hosts = [];
  $('a[href*="streamtape"], a[href*="mixdrop"], a[href*="dood"], a[href*="bigwarp"]').each((_, el) => {
    const href = ($(el).attr("href") || "").trim();
    if (href && !hosts.includes(href)) hosts.push(href);
  });

  const tasks = hosts.map(async (link) => {
    try {
      if (link.includes("streamtape")) return await extractStreamtape(link);
      if (link.includes("mixdrop")) return await extractMixdrop(link);
      if (link.includes("dood")) return await extractDood(link);
      if (link.includes("bigwarp")) return await extractBigWarp(link);
    } catch (e) {
      console.error(`[XM Extractor Fail] ${link}:`, e.message);
    }
    return null;
  });

  const results = (await Promise.all(tasks)).filter(Boolean);
  return results.map((r) => ({
    name: `XMovies\n${r.name} ⚡`,
    title: `${r.name} (Proxy Stream)`,
    url: makeProxyUrl(serverOrigin, { url: r.url, referer: r.referer })
  }));
}

module.exports = {
  prefix: "xm",
  name: "XMoviesForYou",
  catalogs,
  getCatalog,
  getMeta,
  getStreams
};
