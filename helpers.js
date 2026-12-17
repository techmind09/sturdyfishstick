const UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

const SITES = {
  fp: "https://www.fullporn.to",
  bp: "https://brazzpw.xyz",
  wp: "https://watchporn.to",
  td: "https://taboodaddy.com",
  xm: "https://xmoviesforyou.com"
};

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
  const idx = id.indexOf(":");
  if (idx === -1) return null;
  const prefix = id.slice(0, idx);
  const raw = id.slice(idx + 1);
  if (!SITES[prefix]) return null;
  const rel = Buffer.from(raw, "base64url").toString("utf8");
  return { prefix, url: fixUrl(rel, SITES[prefix]) };
}

function makeProxyUrl(serverOrigin, { url, referer, cookie, origin, srcId, page, lbl }) {
  const obj = { u: url, r: referer || "", c: cookie || "", o: origin || "" };
  if (srcId) obj.s = srcId;
  if (page) obj.pg = page;
  if (lbl) obj.l = lbl;
  const payload = Buffer.from(JSON.stringify(obj), "utf8").toString("base64url");
  return `${serverOrigin}/proxy?p=${payload}`;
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
// KTPLAYER DEOBFUSCATOR (Shared by WatchPorn & FullPorn fallback)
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

module.exports = {
  UA,
  SITES,
  fixUrl,
  encodeId,
  decodeId,
  makeProxyUrl,
  extractCookieHeader,
  fetchPage,
  qualityScore,
  extractKtPlayerSlots
};
