const express = require("express");
const cheerio = require("cheerio");

const app = express();
const BASE_URL = "https://www.fullporn.to";
const USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

// All routes from FullVideosProvider.kt grouped into clean Nuvio catalogs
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

const MANIFEST = {
  id: "com.hungrysturdy.fullporn",
  version: "1.0.0",
  name: "FullPorn",
  description: "FullPorn feeds, studios, categories, search & direct streams for Nuvio",
  resources: ["catalog", "meta", "stream"],
  types: ["movie"],
  idPrefixes: ["fp:"],
  behaviorHints: {
    adult: true
  },
  catalogs: [
    {
      type: "movie",
      id: "fullporn_feeds",
      name: "FullPorn Feeds",
      extra: [
        { name: "genre", options: Object.keys(FEEDS), isRequired: false },
        { name: "search", isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },
    {
      type: "movie",
      id: "fullporn_studios",
      name: "FullPorn Studios",
      extra: [
        { name: "genre", options: Object.keys(STUDIOS), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },
    {
      type: "movie",
      id: "fullporn_categories",
      name: "FullPorn Categories",
      extra: [
        { name: "genre", options: Object.keys(CATEGORIES), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    },
    {
      type: "movie",
      id: "fullporn_genres",
      name: "FullPorn Genres",
      extra: [
        { name: "genre", options: Object.keys(GENRES), isRequired: false },
        { name: "skip", isRequired: false }
      ]
    }
  ]
};

// CORS middleware (required by Nuvio & Stremio)
app.use((req, res, next) => {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Headers", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS");
  if (req.method === "OPTIONS") return res.sendStatus(200);
  next();
});

// Helpers
function fixUrl(url) {
  if (!url) return null;
  const trimmed = url.trim();
  if (!trimmed || trimmed.startsWith("data:")) return null;
  if (trimmed.startsWith("//")) return `https:${trimmed}`;
  if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed;
  return `${BASE_URL}${trimmed.startsWith("/") ? "" : "/"}${trimmed}`;
}

function encodeId(fullUrl) {
  const path = fullUrl.startsWith(BASE_URL) ? fullUrl.slice(BASE_URL.length) : fullUrl;
  return `fp:${Buffer.from(path, "utf8").toString("base64url")}`;
}

function decodeId(id) {
  const raw = id.replace(/^fp:/, "");
  const path = Buffer.from(raw, "base64url").toString("utf8");
  return fixUrl(path);
}

async function fetchHtml(url) {
  const res = await fetch(url, {
    headers: {
      "User-Agent": USER_AGENT,
      "Referer": `${BASE_URL}/`,
      "Accept-Language": "en-US,en;q=0.9"
    }
  });
  if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
  return await res.text();
}

function parseExtra(extraStr) {
  const out = {};
  if (!extraStr) return out;
  for (const part of extraStr.split("&")) {
    const idx = part.indexOf("=");
    if (idx === -1) continue;
    const key = decodeURIComponent(part.slice(0, idx));
    const val = decodeURIComponent(part.slice(idx + 1));
    out[key] = val;
  }
  return out;
}

function parseVideoList(html) {
  const $ = cheerio.load(html);
  const metas = [];

  $("div.list-videos div.item").each((_, el) => {
    const item = $(el);
    const anchor = item.find('a[href*="/videos/"]').first();
    if (!anchor.length) return;

    const href = fixUrl(anchor.attr("href"));
    if (!href) return;

    const title =
      item.find("strong.title").first().text().trim() ||
      (anchor.attr("title") || "").trim();
    if (!title) return;

    const img = item.find("img.thumb").first();
    const rawPoster =
      (img.attr("data-src") && img.attr("data-src").trim()) ||
      (img.attr("src") && !img.attr("src").startsWith("data:") ? img.attr("src").trim() : null);

    const poster = fixUrl(rawPoster);
    const is4K = item.find("div.k4").length > 0;

    metas.push({
      id: encodeId(href),
      type: "movie",
      name: is4K ? `[4K] ${title}` : title,
      poster: poster || undefined,
      posterShape: "landscape"
    });
  });

  return metas;
}

function qualityScore(label) {
  const match = String(label || "").match(/(\d{3,4})/);
  return match ? parseInt(match[1], 10) : 0;
}

// Routes
app.get("/", (req, res) => {
  res.json({
    status: "ok",
    manifest: `${req.protocol}://${req.get("host")}/manifest.json`
  });
});

app.get("/manifest.json", (req, res) => {
  res.json(MANIFEST);
});

async function handleCatalog(req, res) {
  try {
    const { id } = req.params;
    const extra = parseExtra(req.params.extra);
    const skip = parseInt(extra.skip || "0", 10) || 0;
    const page = skip > 0 ? Math.floor(skip / 24) + 1 : 1;

    let path = "/latest-updates/";

    if (extra.search) {
      const encodedQuery = extra.search.trim().replace(/\s+/g, "-");
      path = `/search/${encodeURIComponent(encodedQuery)}/`;
    } else if (id === "fullporn_feeds") {
      path = FEEDS[extra.genre] || FEEDS["Latest Videos"];
    } else if (id === "fullporn_studios") {
      path = STUDIOS[extra.genre] || Object.values(STUDIOS)[0];
    } else if (id === "fullporn_categories") {
      path = CATEGORIES[extra.genre] || Object.values(CATEGORIES)[0];
    } else if (id === "fullporn_genres") {
      path = GENRES[extra.genre] || Object.values(GENRES)[0];
    }

    const url = page <= 1 ? `${BASE_URL}${path}` : `${BASE_URL}${path}${page}/`;
    const html = await fetchHtml(url);
    const metas = parseVideoList(html);

    res.setHeader("Cache-Control", "public, max-age=300");
    res.json({ metas });
  } catch (err) {
    console.error("[Catalog Error]", err.message);
    res.json({ metas: [] });
  }
}

app.get("/catalog/:type/:id.json", handleCatalog);
app.get("/catalog/:type/:id/:extra.json", handleCatalog);

app.get("/meta/:type/:id.json", async (req, res) => {
  try {
    const { id } = req.params;
    if (!id.startsWith("fp:")) return res.json({ meta: null });

    const pageUrl = decodeId(id);
    const html = await fetchHtml(pageUrl);
    const $ = cheerio.load(html);

    const ogTitle = $('meta[property="og:title"]').attr("content") || "";
    const title =
      $("#tab_video_info .headline h1").first().text().trim() ||
      ogTitle.split(" - FullPorn")[0].trim();

    if (!title) return res.json({ meta: null });

    const poster = fixUrl(
      $('meta[property="og:image"]').attr("content") ||
        $('video[id^="video-"]').first().attr("poster")
    );

    const rawDesc = ($('meta[name="description"]').attr("content") || "").trim();
    const tags = $("#tab_video_info a.btn_tag")
      .map((_, el) => $(el).text().trim())
      .get()
      .filter(Boolean);
    const actors = $("#tab_video_info a.btn_model")
      .map((_, el) => $(el).text().trim())
      .get()
      .filter(Boolean);
    const channel = $("#tab_video_info a.btn_sponsor").first().text().trim();
    const network = $("#tab_video_info a.btn_sponsor_group").first().text().trim();

    const plotParts = [];
    if (network) plotParts.push(`Network: ${network}`);
    if (channel) plotParts.push(`Studio: ${channel}`);
    if (actors.length) plotParts.push(`Cast: ${actors.join(", ")}`);
    if (rawDesc) plotParts.push(`\n${rawDesc}`);

    res.setHeader("Cache-Control", "public, max-age=600");
    res.json({
      meta: {
        id,
        type: "movie",
        name: title,
        poster: poster || undefined,
        background: poster || undefined,
        posterShape: "landscape",
        description: plotParts.join("\n").trim(),
        genres: tags,
        cast: actors
      }
    });
  } catch (err) {
    console.error("[Meta Error]", err.message);
    res.json({ meta: null });
  }
});

app.get("/stream/:type/:id.json", async (req, res) => {
  try {
    const { id } = req.params;
    if (!id.startsWith("fp:")) return res.json({ streams: [] });

    const pageUrl = decodeId(id);
    const html = await fetchHtml(pageUrl);
    const $ = cheerio.load(html);
    const streams = [];

    $('video[id^="video-"] source').each((_, el) => {
      const videoUrl = ($(el).attr("src") || "").trim();
      const label = ($(el).attr("label") || "").trim();

      if (!videoUrl || /^auto/i.test(label)) return;

      streams.push({
        name: `FullPorn\n${label || "HD"}`,
        title: `Direct Video (${label || "HD"})`,
        url: fixUrl(videoUrl),
        _score: qualityScore(label),
        behaviorHints: {
          notWebReady: true,
          proxyHeaders: {
            request: {
              Referer: pageUrl,
              "User-Agent": USER_AGENT
            }
          }
        }
      });
    });

    if (streams.length === 0) {
      const dlHref = ($("a.info-buttons__download").first().attr("href") || "")
        .split("?download=true")[0]
        .trim();

      if (dlHref) {
        streams.push({
          name: "FullPorn\n720p",
          title: "Direct Download Stream (720p)",
          url: fixUrl(dlHref),
          _score: 720,
          behaviorHints: {
            notWebReady: true,
            proxyHeaders: {
              request: {
                Referer: pageUrl,
                "User-Agent": USER_AGENT
              }
            }
          }
        });
      }
    }

    streams.sort((a, b) => b._score - a._score);
    const cleanStreams = streams.map(({ _score, ...rest }) => rest);

    res.setHeader("Cache-Control", "public, max-age=120");
    res.json({ streams: cleanStreams });
  } catch (err) {
    console.error("[Stream Error]", err.message);
    res.json({ streams: [] });
  }
});

if (!process.env.VERCEL) {
  const PORT = process.env.PORT || 7000;
  app.listen(PORT, () => {
    console.log(`FullPorn Nuvio Addon running at http://localhost:${PORT}/manifest.json`);
  });
}

module.exports = app;
