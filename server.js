const express = require("express");
const cheerio = require("cheerio");
const { Readable } = require("stream");
const { createStreamCache } = require("./stream-cache");
const cachedStreams = createStreamCache();

const app = express();
app.set("trust proxy", true);

const UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

const SITES = {
  fp: "https://www.fullporn.to",
  bp: "https://brazzpw.xyz",
  wp: "https://watchporn.to",
  td: "https://taboodaddy.com",
  xm: "https://xmoviesforyou.com"
};

// ============================================================================
// CATALOG MAPS (All 5 Providers)
// ============================================================================

const FP_FEEDS = {
  "Latest Videos": "/latest-updates/",
  "Trending This Week": "/most-popular/week/",
  "Top Rated": "/top-rated/",
  "Most Viewed": "/most-popular/"
};

const FP_STUDIOS = {
  "Studio: BLACKED": "/networks/blacked/",
  "Studio: SEXMEX": "/networks/sexmex/",
  "Studio: Team Skeet": "/networks/teamskeet-com/",
  "Studio: Freeze": "/networks/freeze/",
  "Studio: Nubiles Porn": "/networks/nubiles-porn-com/",
  "Studio: Adult Time": "/networks/adult-time/",
  "Studio: TUSHY": "/networks/tushy-com/",
  "Studio: Private": "/networks/private/",
  "Studio: Woodman Casting": "/networks/woodman-casting/",
  "Studio: Naughty America": "/networks/naughtyamerica-com/",
  "Studio: Mom Lover": "/networks/mom-lover/",
  "Studio: HotGuysFuck": "/networks/hotguysfuck/",
  "Studio: Kink": "/networks/kink-com/",
  "Studio: Rocco Siffredi": "/networks/rocco-siffredi/",
  "Channel: MILFY": "/sites/milfy/",
  "Channel: My Pervy Family": "/sites/my-pervy-family/",
  "Channel: Bad Milfs": "/sites/bad-milfs/",
  "Channel: Lustery": "/sites/lustery/",
  "Channel: Nubile Films": "/sites/nubile-films/"
};

const FP_CATEGORIES = {
  "Big Tits": "/categories/big-tits/",
  "Blowjob": "/categories/blowjob/",
  "Facial": "/categories/facial/",
  "Handjob": "/categories/handjob/",
  "Blonde": "/categories/blonde/",
  "Doggystyle": "/categories/doggystyle/",
  "Missionary": "/categories/missionary/",
  "Big Ass": "/categories/big-ass/",
  "Riding": "/categories/riding/",
  "Interracial": "/categories/interracial/",
  "Pussy Licking": "/categories/pussy-licking/",
  "Titty Fuck": "/categories/titty-fuck/",
  "Bush": "/categories/bush/",
  "Deepthroat": "/categories/deepthroat/",
  "Reverse Cowgirl": "/categories/reverse-cowgirl/",
  "Cum on Tits": "/categories/cum-on-tits/",
  "69": "/categories/69/",
  "Spooning": "/categories/spooning/",
  "Face Sitting": "/categories/face-sitting/",
  "BBC": "/categories/bbc-big-black-cock/"
};

const FP_GENRES = {
  "4K Ultra HD": "/search/4k/",
  "Indian": "/search/indian/",
  "Stepmom": "/search/Stepmom/",
  "Mom": "/search/Mom/",
  "Stepsister": "/search/Stepsister/",
  "Dad": "/search/Dad/",
  "Japanese": "/search/Japanese/",
  "Anal": "/search/Anal/",
  "Family": "/search/family/",
  "MILF": "/search/Milf/",
  "Best Friend": "/search/best-friend/",
  "Squirting Curvy Girls": "/search/squirting-curvy-girls/",
  "Teen": "/search/Teen/",
  "Swap": "/search/Swap/",
  "Housewives": "/search/Housewives/",
  "Asian": "/search/asian/",
  "Hijab": "/search/Hijab/",
  "Brazzers": "/search/brazzers/",
  "Teen Love": "/search/teen-love/",
  "Oil Massage": "/search/Oil-massage/",
  "Group Sex": "/search/Group-Sex/",
  "Mature": "/search/Mature/",
  "Trans": "/search/trans/",
  "Vintage": "/search/Vintage/",
  "China": "/search/China/",
  "New": "/search/New/",
  "Lesbian": "/search/lesbian/",
  "Japan": "/search/japan/",
  "Party": "/search/Party/",
  "Vixen": "/search/vixen/",
  "Teens": "/search/Teens/",
  "Lena Paul": "/search/Lena-Paul/",
  "Japanese Massage": "/search/Japanese-massage/",
  "Blacked": "/search/blacked/",
  "Sneaky": "/search/sneaky/",
  "Black": "/search/Black/",
  "Bra": "/search/bra/",
  "Abella Danger": "/search/abella-danger/",
  "Oldje": "/search/oldje/",
  "Japanese Oil Massage": "/search/Japanese-oil-massage/",
  "Ass": "/search/ass/",
  "Hairy MILF": "/search/Hairy-Milf/",
  "Bangbros": "/search/Bangbros/",
  "Sex": "/search/sex/",
  "Hairy Babes": "/search/Hairy-babes/",
  "Ass Fingering": "/search/ass-fingering/",
  "Nubiles": "/search/nubiles/",
  "Nina": "/search/nina/",
  "Hairy": "/search/Hairy/",
  "Hairy Blonde": "/search/Hairy-blonde/"
};

const BP_FEEDS = {
  "Newest Videos": "/videos/newest/",
  "Being Watched": "/videos/sortby/beingwatched/",
  "Top Rated": "/videos/sortby/rating/",
  "Most Viewed": "/videos/sortby/views/"
};

const BP_TAGS = {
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

const BP_SITES = {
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

const WP_STUDIOS = {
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

const TD_CATEGORIES = {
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

const XM_STUDIOS = {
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

// ============================================================================
// DYNAMIC FULLPORN CATALOG REGISTRY (Every Feed, Studio, Category & Genre)
// ============================================================================

const FP_ALL_MAP = {};

function makeFpSlug(prefix, label) {
  return `${prefix}_${label
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "")}`;
}

function buildFpCatalogs() {
  const list = [];

  const register = (groupMap, prefix, displayPrefix, includeSearch = false) => {
    for (const [label, path] of Object.entries(groupMap)) {
      const catId = makeFpSlug(prefix, label);
      FP_ALL_MAP[catId] = path;
      const extra = [];
      if (includeSearch) extra.push({ name: "search", isRequired: false });
      extra.push({ name: "skip", isRequired: false });
      list.push({
        type: "movie",
        id: catId,
        name: displayPrefix ? `FullPorn • ${displayPrefix}: ${label}` : `FullPorn • ${label}`,
        extra
      });
    }
  };

  register(FP_FEEDS, "fp_feed", "", true);
  register(FP_STUDIOS, "fp_studio", "");
  register(FP_CATEGORIES, "fp_cat", "Category");
  register(FP_GENRES, "fp_genre", "Genre");

  return list;
}

const FP_DIRECT_CATALOGS = buildFpCatalogs();

// ============================================================================
// MANIFEST (All FullPorn Categories + Multi-Server Search)
// ============================================================================

const MANIFEST = {
  id: "com.hungrysturdy.nsfwmulti",
  version: "2.3.0",
  name: "NSFW Multi-Server",
  description: "FullPorn (All 93 Categories), BrazzPW, WatchPorn, Taboodaddy & XMoviesForYou with Anti-410 Proxy for Nuvio",
  resources: ["catalog", "meta", "stream"],
  types: ["movie"],
  idPrefixes: ["fp:", "bp:", "wp:", "td:", "xm:"],
  behaviorHints: { adult: true },
  catalogs: [
    // --- FullPorn (All 93 Direct Catalogs: Feeds, Studios, Categories & Genres) ---
    ...FP_DIRECT_CATALOGS,

    // --- BrazzPW ---
    {
      type: "movie",
      id: "bp_newest",
      name: "BrazzPW • Newest",
      extra: [
        { name: "genre", options: Object.keys(BP_FEEDS), isRequired: false },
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
        { name: "genre", options: Object.keys(BP_SITES), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },
    {
      type: "movie",
      id: "bp_tags",
      name: "BrazzPW • Tags",
      extra: [
        { name: "genre", options: Object.keys(BP_TAGS), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },

    // --- WatchPorn ---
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
        { name: "genre", options: Object.keys(WP_STUDIOS), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },

    // --- Taboodaddy ---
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
        { name: "genre", options: Object.keys(TD_CATEGORIES), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },

    // --- XMoviesForYou ---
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
        { name: "genre", options: Object.keys(XM_STUDIOS), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    }
  ]
};

// ============================================================================
// MIDDLEWARE & CORE HELPERS
// ============================================================================

app.use((req, res, next) => {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Headers", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS");
  if (req.method === "OPTIONS") return res.sendStatus(200);
  next();
});

function getServerOrigin(req) {
  const proto = (req.headers["x-forwarded-proto"] || req.protocol || "http").split(",")[0].trim();
  const host = (req.headers["x-forwarded-host"] || req.get("host")).split(",")[0].trim();
  return `${proto}://${host}`;
}

function fixUrl(url, base) {
  if (!url) return null;
  const t = String(url).trim();
  if (!t || t.startsWith("data:") || t.startsWith("javascript:")) return null;
  if (t.startsWith("//")) return `https:${t}`;
  if (/^https?:\/\//i.test(t)) return t;
  if (!base) return t;
  return `${base.replace(/\/$/, "")}${t.startsWith("/") ? "" : "/"}${t}`;
}

function encodeId(prefix, fullUrl) {
  const base = SITES[prefix];
  const rel = base && fullUrl.startsWith(base) ? fullUrl.slice(base.length) : fullUrl;
  return `${prefix}:${Buffer.from(rel, "utf8").toString("base64url")}`;
}

function decodeId(id) {
  if (typeof id !== "string" || id.length > 4096) return null;
  const idx = id.indexOf(":");
  if (idx === -1) return null;
  const prefix = id.slice(0, idx);
  const raw = id.slice(idx + 1);
  if (!SITES[prefix]) return null;
  const rel = Buffer.from(raw, "base64url").toString("utf8");
  try {
    const url = new URL(fixUrl(rel, SITES[prefix]));
    const allowed = new URL(SITES[prefix]);
    if (!["http:", "https:"].includes(url.protocol) || url.username || url.password ||
        url.hostname.replace(/^www\./, "") !== allowed.hostname.replace(/^www\./, "")) return null;
    return { prefix, url: url.href };
  } catch { return null; }
}

function makeProxyUrl(serverOrigin, { url, referer, cookie, origin, srcId, page, lbl }) {
  const obj = { u: url, r: referer || "", c: cookie || "", o: origin || "" };
  if (srcId) obj.s = srcId;
  if (page) obj.pg = page;
  if (lbl) obj.l = lbl;
  const payload = Buffer.from(JSON.stringify(obj), "utf8").toString("base64url");
  return `${serverOrigin}/proxy?p=${payload}`;
}

function parseExtra(extraStr) {
  const out = {};
  if (!extraStr) return out;
  for (const part of extraStr.split("&")) {
    const idx = part.indexOf("=");
    if (idx === -1) continue;
    out[decodeURIComponent(part.slice(0, idx))] = decodeURIComponent(part.slice(idx + 1));
  }
  return out;
}

function extractCookieHeader(res) {
  let setCookies = [];
  if (typeof res.headers.getSetCookie === "function") {
    setCookies = res.headers.getSetCookie();
  } else {
    const raw = res.headers.get("set-cookie");
    if (raw) setCookies = [raw];
  }
  return setCookies
    .map((c) => c.split(";")[0].trim())
    .filter(Boolean)
    .join("; ");
}

async function fetchPage(url, { referer, cookie, timeout = 18000 } = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeout);
  try {
    const headers = {
      "User-Agent": UA,
      Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
      "Accept-Language": "en-US,en;q=0.9"
    };
    if (referer) headers["Referer"] = referer;
    if (cookie) headers["Cookie"] = cookie;

    const res = await fetch(url, { headers, redirect: "follow", signal: controller.signal });
    const text = await res.text();
    const cookies = extractCookieHeader(res);
    return { ok: res.ok, status: res.status, text, cookies, finalUrl: res.url };
  } finally {
    clearTimeout(timer);
  }
}

function qualityScore(label) {
  const m = String(label || "").match(/(\d{3,4})/);
  return m ? parseInt(m[1], 10) : 0;
}

// ============================================================================
// KTPLAYER DEOBFUSCATOR
// ============================================================================

function ktLicenseToken(licenseCode) {
  const license = String(licenseCode || "").replace(/\$/g, "");
  if (!license || /[^0-9]/.test(license)) return [];
  const digits = [...license].map((c) => c.charCodeAt(0) - 48);
  const masked = license.replace(/0/g, "1");
  const center = Math.floor(masked.length / 2);
  const front = BigInt(masked.slice(0, center + 1));
  const back = BigInt(masked.slice(center));
  const diff = front >= back ? front - back : back - front;
  const scaled = (4n * diff).toString().slice(0, center + 1);

  const token = [];
  for (let i = 0; i < scaled.length; i++) {
    const chVal = scaled.charCodeAt(i) - 48;
    for (let offset = 0; offset < 4; offset++) {
      if (i + offset >= digits.length) return [];
      token.push((digits[i + offset] + chVal) % 10);
    }
  }
  return token;
}

function ktDeobfuscate(url, license) {
  if (!url.startsWith("function/0/")) return url;
  const raw = url.slice("function/0/".length);
  const token = ktLicenseToken(license);
  if (token.length < 32) return null;

  const schemeEnd = raw.indexOf("://");
  const hostEnd = schemeEnd < 0 ? -1 : raw.indexOf("/", schemeEnd + 3);
  if (hostEnd < 0) return null;

  const rest = raw.slice(hostEnd);
  const qIdx = rest.indexOf("?");
  const path = qIdx >= 0 ? rest.slice(0, qIdx) : rest;
  const query = qIdx >= 0 ? rest.slice(qIdx) : "";
  const parts = path.split("/");
  if (parts.length < 4 || parts[3].length < 32) return null;

  const hash = parts[3].slice(0, 32);
  const indices = Array.from({ length: 32 }, (_, i) => i);
  let accum = 0;

  for (let source = 31; source >= 0; source--) {
    accum += token[source];
    const target = (source + accum) % 32;
    const tmp = indices[source];
    indices[source] = indices[target];
    indices[target] = tmp;
  }

  parts[3] = indices.map((i) => hash[i]).join("") + parts[3].slice(32);
  return raw.slice(0, hostEnd) + parts.join("/") + query;
}

function extractKtPlayerSlots(html) {
  const vars = {};
  const re = /(video_(?:alt_)?url\d*(?:_text)?)\s*:\s*(['"])(.*?)\2/g;
  let m;
  while ((m = re.exec(html)) !== null) {
    if (!(m[1] in vars)) vars[m[1]] = m[3].trim();
  }
  const licMatch = html.match(/license_code\s*:\s*(['"])([^'"]*)\1/);
  const license = licMatch ? licMatch[2] : "";
  const mediaRe = /\/get_file\/|remote_control\.php|\.(?:mp4|m4v|mov|mkv|webm|m3u8|mpd)(?:[/?#&]|$)/i;

  const slots = [];
  for (const [key, val] of Object.entries(vars)) {
    if (!/^video_(?:alt_)?url\d*$/.test(key) || !val) continue;
    const real = ktDeobfuscate(val, license);
    if (real && real.startsWith("http") && mediaRe.test(real)) {
      slots.push({
        key,
        url: real,
        label: vars[`${key}_text`] || "HD"
      });
    }
  }
  return slots;
}

// ============================================================================
// EXTERNAL HOST EXTRACTORS (XMoviesForYou)
// ============================================================================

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
  const { text } = await fetchPage(embedUrl, { referer: SITES.xm, timeout: 10000 });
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
  const { text } = await fetchPage(cleanUrl, { referer: SITES.xm, timeout: 10000 });
  const unpacked = unpackJs(text) || text;
  const m = unpacked.match(/MDCore\.wurl\s*=\s*["']([^"']+)["']/);
  if (!m) return null;
  const url = m[1].startsWith("//") ? `https:${m[1]}` : m[1];
  return { name: "Mixdrop", url, referer: cleanUrl };
}

async function extractDood(embedUrl) {
  const u = new URL(embedUrl);
  const { text } = await fetchPage(embedUrl, { referer: SITES.xm, timeout: 10000 });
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
  const { text } = await fetchPage(embedUrl, { referer: SITES.xm, timeout: 10000 });
  const unpacked = unpackJs(text) || text;
  const m = unpacked.match(/file\s*:\s*["'](https?:\/\/[^"']+\.(?:mp4|m3u8)[^"']*)["']/i);
  if (!m) return null;
  return { name: "BigWarp", url: m[1], referer: embedUrl };
}

// ============================================================================
// PROVIDER 1: FULLPORN
// ============================================================================

async function extractFpRaw(pageUrl) {
  const { text, cookies } = await fetchPage(pageUrl, { referer: `${SITES.fp}/` });
  const $ = cheerio.load(text);
  const found = [];

  $('video[id^="video-"] source').each((_, el) => {
    const src = fixUrl($(el).attr("src"), SITES.fp);
    const label = ($(el).attr("label") || "HD").trim();
    if (!src || /^auto/i.test(label)) return;
    found.push({ url: src, label });
  });

  if (found.length === 0) {
    extractKtPlayerSlots(text).forEach((s) => found.push({ url: s.url, label: s.label }));
  }

  if (found.length === 0) {
    const dl = ($("a.info-buttons__download").first().attr("href") || "").split("?download=true")[0].trim();
    const fixed = fixUrl(dl, SITES.fp);
    if (fixed) found.push({ url: fixed, label: "720p" });
  }

  found.sort((a, b) => qualityScore(b.label) - qualityScore(a.label));
  return { found, cookies };
}

async function fpCatalog(catId, extra, page) {
  let path = "/latest-updates/";
  if (extra.search) {
    path = `/search/${encodeURIComponent(extra.search.trim().replace(/\s+/g, "-"))}/`;
  } else if (FP_ALL_MAP[catId]) {
    path = FP_ALL_MAP[catId];
  } else if (catId === "fp_latest") {
    path = FP_FEEDS[extra.genre] || "/latest-updates/";
  } else if (catId === "fp_trending") {
    path = "/most-popular/week/";
  } else if (catId === "fp_top") {
    path = "/top-rated/";
  } else if (catId === "fp_4k") {
    path = "/search/4k/";
  } else if (catId === "fp_indian") {
    path = "/search/indian/";
  } else if (catId === "fp_studios") {
    path = FP_STUDIOS[extra.genre] || Object.values(FP_STUDIOS)[0];
  } else if (catId === "fp_categories") {
    path = FP_CATEGORIES[extra.genre] || Object.values(FP_CATEGORIES)[0];
  } else if (catId === "fp_genres") {
    path = FP_GENRES[extra.genre] || Object.values(FP_GENRES)[0];
  }

  const url = page <= 1 ? `${SITES.fp}${path}` : `${SITES.fp}${path}${page}/`;
  const { text } = await fetchPage(url, { referer: `${SITES.fp}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("div.list-videos div.item").each((_, el) => {
    const item = $(el);
    const a = item.find('a[href*="/videos/"]').first();
    const href = fixUrl(a.attr("href"), SITES.fp);
    if (!href) return;
    const title = item.find("strong.title").first().text().trim() || (a.attr("title") || "").trim();
    if (!title) return;
    const img = item.find("img.thumb").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("src"), SITES.fp);
    const is4k = item.find("div.k4").length > 0;

    metas.push({
      id: encodeId("fp", href),
      type: "movie",
      name: is4k ? `[4K] ${title}` : title,
      poster: poster || undefined,
      posterShape: "landscape"
    });
  });
  return metas;
}

async function fpMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.fp}/` });
  const $ = cheerio.load(text);
  const title =
    $("#tab_video_info .headline h1").first().text().trim() ||
    ($('meta[property="og:title"]').attr("content") || "").split(" - FullPorn")[0].trim();
  if (!title) return null;

  const poster = fixUrl(
    $('meta[property="og:image"]').attr("content") || $('video[id^="video-"]').first().attr("poster"),
    SITES.fp
  );
  const desc = ($('meta[name="description"]').attr("content") || "").trim();
  const tags = $("#tab_video_info a.btn_tag").map((_, e) => $(e).text().trim()).get().filter(Boolean);
  const actors = $("#tab_video_info a.btn_model").map((_, e) => $(e).text().trim()).get().filter(Boolean);
  const channel = $("#tab_video_info a.btn_sponsor").first().text().trim();
  const network = $("#tab_video_info a.btn_sponsor_group").first().text().trim();

  const lines = [];
  if (network) lines.push(`Network: ${network}`);
  if (channel) lines.push(`Studio: ${channel}`);
  if (actors.length) lines.push(`Cast: ${actors.join(", ")}`);
  if (desc) lines.push(`\n${desc}`);

  return {
    id,
    type: "movie",
    name: title,
    poster: poster || undefined,
    background: poster || undefined,
    posterShape: "landscape",
    description: lines.join("\n").trim(),
    genres: tags,
    cast: actors
  };
}

async function fpStreams(pageUrl, serverOrigin) {
  const { found, cookies } = await extractFpRaw(pageUrl);
  return found.map((item) => ({
    name: `FullPorn\n${item.label} ⚡`,
    title: `Proxy Stream (${item.label}) • Anti-410`,
    url: makeProxyUrl(serverOrigin, {
      url: item.url,
      referer: pageUrl,
      cookie: cookies,
      srcId: "fp",
      page: pageUrl,
      lbl: item.label
    })
  }));
}

// ============================================================================
// PROVIDER 2: BRAZZPW
// ============================================================================

async function bpCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${SITES.bp}/search/?s=${q}` : `${SITES.bp}/search/page/${page}/?s=${q}`;
  } else {
    let path = "/videos/newest/";
    if (catId === "bp_newest") path = BP_FEEDS[extra.genre] || "/videos/newest/";
    else if (catId === "bp_watching") path = "/videos/sortby/beingwatched/";
    else if (catId === "bp_top") path = "/videos/sortby/rating/";
    else if (catId === "bp_sites") path = BP_SITES[extra.genre] || Object.values(BP_SITES)[0];
    else if (catId === "bp_tags") path = BP_TAGS[extra.genre] || Object.values(BP_TAGS)[0];
    url = page <= 1 ? `${SITES.bp}${path}` : `${SITES.bp}${path}page/${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${SITES.bp}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("article.loop-video").each((_, el) => {
    const item = $(el);
    const a = item.find("a").first();
    const href = fixUrl(a.attr("href"), SITES.bp);
    if (!href) return;
    const rawHeader = item.find("header.entry-header span").first().text();
    const afterColon = rawHeader.includes(":") ? rawHeader.split(":").slice(1).join(":").trim() : rawHeader.trim();
    const title = afterColon || (a.attr("title") || "").trim() || (item.find("img").first().attr("alt") || "").trim();
    if (!title) return;
    const img = item.find("img").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("src"), SITES.bp);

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

async function bpMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.bp}/` });
  const $ = cheerio.load(text);
  const title = $("h1.entry-title").first().text().trim();
  if (!title) return null;

  const poster = fixUrl($('meta[itemprop="thumbnailUrl"]').attr("content"), SITES.bp);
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

async function bpStreams(pageUrl, serverOrigin) {
  const { text: pageHtml } = await fetchPage(pageUrl, { referer: `${SITES.bp}/` });
  const $ = cheerio.load(pageHtml);
  const playerUrl = fixUrl($('iframe[name="player"]').first().attr("src"), SITES.bp);
  if (!playerUrl) return [];

  const { text: playerText, cookies } = await fetchPage(playerUrl, { referer: `${SITES.bp}/` });

  const subtitles = [];
  const subRe = /file:\s*"([^"]+\.(?:vtt|srt))"/g;
  let sm;
  while ((sm = subRe.exec(playerText)) !== null) {
    const subUrl = fixUrl(sm[1], SITES.bp);
    if (subUrl) subtitles.push({ id: `bp_sub_${subtitles.length}`, url: subUrl, lang: "eng" });
  }

  const m = playerText.match(/src:\s*"([^"]+)"/);
  if (!m || !m[1]) return [];
  let m3u8Url = m[1];
  if (m3u8Url.startsWith("/")) m3u8Url = `${SITES.bp}${m3u8Url}`;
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

// ============================================================================
// PROVIDER 3: WATCHPORN (KtPlayer Deobfuscator + Anti-410 Proxy)
// ============================================================================

async function extractWpRaw(pageUrl) {
  const { text, cookies } = await fetchPage(pageUrl, { referer: `${SITES.wp}/` });
  const slots = extractKtPlayerSlots(text).sort((a, b) => qualityScore(b.label) - qualityScore(a.label));

  const subtitles = [];
  const subRe = /file:\s*"([^"]+\.(?:vtt|srt))"/g;
  let sm;
  while ((sm = subRe.exec(text)) !== null) {
    const subUrl = fixUrl(sm[1], SITES.wp);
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

async function wpCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    url = `${SITES.wp}/search/?q=${encodeURIComponent(extra.search.trim())}&from_videos=${page}`;
  } else {
    let path = "/top-rated/";
    if (catId === "wp_top") path = "/top-rated/";
    else if (catId === "wp_popular") path = "/most-popular/";
    else if (catId === "wp_studios") path = WP_STUDIOS[extra.genre] || Object.values(WP_STUDIOS)[0];
    url = page <= 1 ? `${SITES.wp}${path}` : `${SITES.wp}${path}${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${SITES.wp}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("div.wp-card").each((_, el) => {
    const item = $(el);
    const a = item.find("a.wp-card__link").first();
    const title = (a.attr("title") || "").trim();
    const href = fixUrl(a.attr("href"), SITES.wp);
    if (!title || !href) return;
    const img = item.find("img.thumb").first();
    const poster = fixUrl(img.attr("data-webp") || img.attr("data-src") || img.attr("src"), SITES.wp);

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

async function wpMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.wp}/` });
  const $ = cheerio.load(text);
  const title = $("h1.wp-vi__title").first().text().trim();
  if (!title) return null;

  const poster = fixUrl($('meta[property="og:image"]').attr("content"), SITES.wp);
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

async function wpStreams(pageUrl, serverOrigin) {
  const { slots, cookies, subtitles } = await extractWpRaw(pageUrl);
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

// ============================================================================
// PROVIDER 4: TABOODADDY
// ============================================================================

function tdDecodePlayerTag(qRaw) {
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

async function tdCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${SITES.td}/?s=${q}` : `${SITES.td}/page/${page}/?s=${q}`;
  } else {
    const path = catId === "td_categories" ? TD_CATEGORIES[extra.genre] || "/" : "/";
    const base = `${SITES.td}${path}`;
    url = page <= 1 ? base : `${base}page/${page}/`;
  }

  const { text } = await fetchPage(url, { referer: `${SITES.td}/` });
  const $ = cheerio.load(text);
  const metas = [];
  const seen = new Set();

  $("div.video-block, div.thumb-block, article.loop-video").each((_, el) => {
    const item = $(el);
    const a = item.find("a.thumb[href], a[href]").first();
    const href = fixUrl(a.attr("href"), SITES.td);
    if (!href || seen.has(href)) return;
    if (/\/(category|page|tag)\/|\?s=|\/feed/i.test(href)) return;

    const title =
      item.find(".title, h2, h3, .entry-title").first().text().trim() ||
      (a.attr("title") || "").trim() ||
      (item.find("img[alt]").first().attr("alt") || "").trim();
    if (!title) return;

    const img = item.find("img[data-src], img[src], img[data-lazy-src]").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("data-lazy-src") || img.attr("src"), SITES.td);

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

async function tdMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.td}/` });
  const $ = cheerio.load(text);
  const title = $("h1").first().text().trim() || ($('meta[property="og:title"]').attr("content") || "").trim() || "Video";
  const poster = fixUrl(
    $('meta[itemprop="thumbnailUrl"]').attr("content") || $('meta[property="og:image"]').attr("content"),
    SITES.td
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

async function tdStreams(pageUrl, serverOrigin) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.td}/` });
  const $ = cheerio.load(text);
  const links = new Set();

  const contentUrl = ($('meta[itemprop="contentUrl"]').attr("content") || "").replace(/&amp;/g, "&").trim();
  if (contentUrl.startsWith("http") && !isAdHost(contentUrl)) links.add(contentUrl);

  $("iframe[src]").each((_, el) => {
    const src = ($(el).attr("src") || "").replace(/&amp;/g, "&");
    const m = src.match(/[?&]q=([^&]+)/);
    if (m) {
      const dec = tdDecodePlayerTag(m[1]);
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
      url: makeProxyUrl(serverOrigin, { url, referer: `${SITES.td}/`, origin: SITES.td })
    });
  }
  return streams;
}

// ============================================================================
// PROVIDER 5: XMOVIESFORYOU
// ============================================================================

async function xmCatalog(catId, extra, page) {
  let url;
  if (extra.search) {
    const q = encodeURIComponent(extra.search.trim());
    url = page <= 1 ? `${SITES.xm}/search?q=${q}` : `${SITES.xm}/search?q=${q}&page=${page}`;
  } else {
    let path = "/studio/blacked";
    if (catId === "xm_blacked") path = "/studio/blacked";
    else if (catId === "xm_brazzers") path = "/studio/brazzersexxtra";
    else if (catId === "xm_deeper") path = "/studio/deeper";
    else if (catId === "xm_studios") path = XM_STUDIOS[extra.genre] || Object.values(XM_STUDIOS)[0];
    url = page <= 1 ? `${SITES.xm}${path}` : `${SITES.xm}${path}?page=${page}`;
  }

  const { text } = await fetchPage(url, { referer: `${SITES.xm}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("a.group.flex.flex-col").each((_, el) => {
    const item = $(el);
    const rawTitle = item.find("h3").first().text().trim();
    if (!rawTitle) return;
    const title = rawTitle.replace(/\[.*?\]/g, "").trim();
    const href = fixUrl(item.attr("href"), SITES.xm);
    if (!href) return;
    const poster = fixUrl(item.find("img").first().attr("src"), SITES.xm);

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

async function xmMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.xm}/` });
  const $ = cheerio.load(text);
  const title = $("h1").first().text().trim();
  if (!title) return null;

  const poster = fixUrl(
    $("#player img").first().attr("src") || $('meta[property="og:image"]').attr("content"),
    SITES.xm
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

async function xmStreams(pageUrl, serverOrigin) {
  const { text } = await fetchPage(pageUrl, { referer: `${SITES.xm}/` });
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

// ============================================================================
// BUILT-IN VIDEO & HLS PROXY (GET + HEAD + Auto-Refresh on 410 / 403)
// ============================================================================

async function refreshExpiredTarget(srcId, pageUrl, preferredLabel) {
  try {
    if (srcId === "fp") {
      const { found, cookies } = await extractFpRaw(pageUrl);
      const match = found.find((f) => f.label === preferredLabel) || found[0];
      if (match) return { url: match.url, cookie: cookies };
    } else if (srcId === "wp") {
      const { slots, cookies } = await extractWpRaw(pageUrl);
      const match = slots.find((s) => s.label === preferredLabel) || slots[0];
      if (match) return { url: match.url, cookie: cookies };
    }
  } catch (e) {
    console.error(`[Auto-Refresh Error ${srcId}]`, e.message);
  }
  return null;
}

async function handleProxy(req, res) {
  const controller = new AbortController();
  res.on("close", () => controller.abort());

  try {
    if (!req.query.p) return res.status(400).send("Missing payload");
    const payload = JSON.parse(Buffer.from(String(req.query.p), "base64url").toString("utf8"));
    let targetUrl = payload.u;
    let cookie = payload.c || "";
    const referer = payload.r || "";
    const origin = payload.o || "";

    if (!targetUrl || !/^https?:\/\//i.test(targetUrl)) return res.status(400).send("Invalid URL");

    const buildHeaders = (ck) => {
      const h = { "User-Agent": UA, Accept: "*/*" };
      if (referer) h["Referer"] = referer;
      if (origin) h["Origin"] = origin;
      if (ck) h["Cookie"] = ck;
      if (req.headers.range) h["Range"] = req.headers.range;
      return h;
    };

    const method = req.method === "HEAD" ? "HEAD" : "GET";
    let upstream = await fetch(targetUrl, {
      method,
      headers: buildHeaders(cookie),
      redirect: "follow",
      signal: controller.signal
    });

    if ((upstream.status === 410 || upstream.status === 403) && payload.s && payload.pg) {
      upstream.body?.cancel?.().catch(() => {});
      const fresh = await refreshExpiredTarget(payload.s, payload.pg, payload.l);
      if (fresh && fresh.url) {
        targetUrl = fresh.url;
        cookie = fresh.cookie || cookie;
        upstream = await fetch(targetUrl, {
          method,
          headers: buildHeaders(cookie),
          redirect: "follow",
          signal: controller.signal
        });
      }
    }

    const contentType = upstream.headers.get("content-type") || "";
    const finalUrl = upstream.url || targetUrl;
    const isHls =
      /mpegurl/i.test(contentType) || /\.m3u8(\?|$)/i.test(finalUrl) || /\.m3u8(\?|$)/i.test(targetUrl);

    if (isHls && upstream.ok && method !== "HEAD") {
      const playlist = await upstream.text();
      const serverOrigin = getServerOrigin(req);
      const wrap = (raw) => {
        const abs = new URL(raw, finalUrl).href;
        return makeProxyUrl(serverOrigin, { url: abs, referer, cookie, origin });
      };

      const rewritten = playlist
        .split(/\r?\n/)
        .map((line) => {
          const trimmed = line.trim();
          if (!trimmed) return line;
          if (trimmed.startsWith("#")) {
            return line.replace(/URI="([^"]+)"/g, (_, uri) => `URI="${wrap(uri)}"`);
          }
          return wrap(trimmed);
        })
        .join("\n");

      res.status(200);
      res.setHeader("Content-Type", "application/vnd.apple.mpegurl");
      res.setHeader("Cache-Control", "no-store");
      return res.send(rewritten);
    }

    res.status(upstream.status);
    const passHeaders = [
      "content-type",
      "content-length",
      "content-range",
      "accept-ranges",
      "etag",
      "last-modified"
    ];
    for (const h of passHeaders) {
      const v = upstream.headers.get(h);
      if (v) res.setHeader(h, v);
    }
    if (!upstream.headers.get("accept-ranges")) {
      res.setHeader("Accept-Ranges", "bytes");
    }
    res.setHeader("Cache-Control", "no-store");

    if (method === "HEAD" || !upstream.body) return res.end();
    const nodeStream = Readable.fromWeb(upstream.body);
    nodeStream.on("error", () => {
      if (!res.headersSent) res.status(502);
      res.end();
    });
    nodeStream.pipe(res);
  } catch (err) {
    if (err.name === "AbortError") return;
    console.error("[Proxy Error]", err.message);
    if (!res.headersSent) res.status(502).send("Proxy stream failed");
  }
}

app.get("/proxy", handleProxy);
app.head("/proxy", handleProxy);

// ============================================================================
// STREMIO / NUVIO ROUTES
// ============================================================================

app.get("/", (req, res) => {
  res.json({
    status: "ok",
    version: MANIFEST.version,
    servers: ["FullPorn", "BrazzPW", "WatchPorn", "Taboodaddy", "XMoviesForYou"],
    catalogs: MANIFEST.catalogs.length,
    manifest: `${getServerOrigin(req)}/manifest.json`
  });
});

app.get("/manifest.json", (req, res) => {
  res.setHeader("Cache-Control", "no-cache");
  res.json(MANIFEST);
});

async function handleCatalog(req, res) {
  try {
    const { id } = req.params;
    const extra = parseExtra(req.params.extra);
    const skip = parseInt(extra.skip || "0", 10) || 0;
    const page = skip > 0 ? Math.floor(skip / 24) + 1 : 1;

    let metas = [];
    if (id.startsWith("fp_")) metas = await fpCatalog(id, extra, page);
    else if (id.startsWith("bp_")) metas = await bpCatalog(id, extra, page);
    else if (id.startsWith("wp_")) metas = await wpCatalog(id, extra, page);
    else if (id.startsWith("td_")) metas = await tdCatalog(id, extra, page);
    else if (id.startsWith("xm_")) metas = await xmCatalog(id, extra, page);

    res.setHeader("Cache-Control", "public, max-age=180");
    res.json({ metas });
  } catch (err) {
    console.error(`[Catalog Error ${req.params.id}]`, err.message);
    res.json({ metas: [] });
  }
}

app.get("/catalog/:type/:id.json", handleCatalog);
app.get("/catalog/:type/:id/:extra.json", handleCatalog);

app.get("/meta/:type/:id.json", async (req, res) => {
  try {
    const decoded = decodeId(req.params.id);
    if (!decoded) return res.json({ meta: null });

    let meta = null;
    if (decoded.prefix === "fp") meta = await fpMeta(req.params.id, decoded.url);
    else if (decoded.prefix === "bp") meta = await bpMeta(req.params.id, decoded.url);
    else if (decoded.prefix === "wp") meta = await wpMeta(req.params.id, decoded.url);
    else if (decoded.prefix === "td") meta = await tdMeta(req.params.id, decoded.url);
    else if (decoded.prefix === "xm") meta = await xmMeta(req.params.id, decoded.url);

    res.setHeader("Cache-Control", "public, max-age=300");
    res.json({ meta });
  } catch (err) {
    console.error(`[Meta Error ${req.params.id}]`, err.message);
    res.json({ meta: null });
  }
});

app.get("/stream/:type/:id.json", async (req, res) => {
  try {
    const decoded = decodeId(req.params.id);
    if (!decoded) return res.json({ streams: [] });

    const serverOrigin = getServerOrigin(req);
    const loaders = { fp: fpStreams, bp: bpStreams, wp: wpStreams, td: tdStreams, xm: xmStreams };
    const streams = await cachedStreams(JSON.stringify([decoded.prefix, decoded.url, serverOrigin]),
      () => loaders[decoded.prefix](decoded.url, serverOrigin));

    res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
    res.json({ streams });
  } catch (err) {
    console.error(`[Stream Error ${req.params.id}]`, err.message);
    res.json({ streams: [] });
  }
});

if (require.main === module && !process.env.VERCEL) {
  const PORT = process.env.PORT || 7000;
  app.listen(PORT, "0.0.0.0", () => {
    console.log(`NSFW Multi-Server Nuvio Addon live at http://localhost:${PORT}/manifest.json`);
  });
}

module.exports = app;
