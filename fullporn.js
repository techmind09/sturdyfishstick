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

const BASE = SITES.fp;

const FEEDS = {
  "Latest Videos": "/latest-updates/",
  "Trending This Week": "/most-popular/week/",
  "Top Rated": "/top-rated/",
  "Most Viewed": "/most-popular/"
};

const STUDIOS = {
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

const CATEGORIES = {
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

const GENRES = {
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

const ALL_MAP = {};

function makeSlug(prefix, label) {
  return `${prefix}_${label
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "")}`;
}

function buildCatalogs() {
  const list = [];
  const register = (groupMap, prefix, displayPrefix, includeSearch = false) => {
    for (const [label, path] of Object.entries(groupMap)) {
      const catId = makeSlug(prefix, label);
      ALL_MAP[catId] = path;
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

  register(FEEDS, "fp_feed", "", true);
  register(STUDIOS, "fp_studio", "");
  register(CATEGORIES, "fp_cat", "Category");
  register(GENRES, "fp_genre", "Genre");
  return list;
}

const catalogs = buildCatalogs();

async function extractRaw(pageUrl) {
  const { text, cookies } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const found = [];

  $('video[id^="video-"] source').each((_, el) => {
    const src = fixUrl($(el).attr("src"), BASE);
    const label = ($(el).attr("label") || "HD").trim();
    if (!src || /^auto/i.test(label)) return;
    found.push({ url: src, label });
  });

  if (found.length === 0) {
    extractKtPlayerSlots(text).forEach((s) => found.push({ url: s.url, label: s.label }));
  }

  if (found.length === 0) {
    const dl = ($("a.info-buttons__download").first().attr("href") || "").split("?download=true")[0].trim();
    const fixed = fixUrl(dl, BASE);
    if (fixed) found.push({ url: fixed, label: "720p" });
  }

  found.sort((a, b) => qualityScore(b.label) - qualityScore(a.label));
  return { found, cookies };
}

async function getCatalog(catId, extra, page) {
  let path = "/latest-updates/";
  if (extra.search) {
    path = `/search/${encodeURIComponent(extra.search.trim().replace(/\s+/g, "-"))}/`;
  } else if (ALL_MAP[catId]) {
    path = ALL_MAP[catId];
  }

  const url = page <= 1 ? `${BASE}${path}` : `${BASE}${path}${page}/`;
  const { text } = await fetchPage(url, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const metas = [];

  $("div.list-videos div.item").each((_, el) => {
    const item = $(el);
    const a = item.find('a[href*="/videos/"]').first();
    const href = fixUrl(a.attr("href"), BASE);
    if (!href) return;
    const title = item.find("strong.title").first().text().trim() || (a.attr("title") || "").trim();
    if (!title) return;
    const img = item.find("img.thumb").first();
    const poster = fixUrl(img.attr("data-src") || img.attr("src"), BASE);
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

async function getMeta(id, pageUrl) {
  const { text } = await fetchPage(pageUrl, { referer: `${BASE}/` });
  const $ = cheerio.load(text);
  const title =
    $("#tab_video_info .headline h1").first().text().trim() ||
    ($('meta[property="og:title"]').attr("content") || "").split(" - FullPorn")[0].trim();
  if (!title) return null;

  const poster = fixUrl(
    $('meta[property="og:image"]').attr("content") || $('video[id^="video-"]').first().attr("poster"),
    BASE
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

async function getStreams(pageUrl, serverOrigin) {
  const { found, cookies } = await extractRaw(pageUrl);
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

module.exports = {
  prefix: "fp",
  name: "FullPorn",
  catalogs,
  getCatalog,
  getMeta,
  getStreams,
  extractRaw
};
