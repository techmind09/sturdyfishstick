package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.*
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException

class JavtifulProvider : MainAPI() {

    override var mainUrl = "https://javtiful.com"
    override var name = "Javtiful"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val SUBTITLECAT_URL = "https://www.subtitlecat.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val PLAYBACK_TOKEN_REGEX =
            Regex("""(?i)(?:https?://[^"'\s<>\\]*)?/playback/token=[A-Za-z0-9_=%&.\-]+""")
        private val MEDIA_URL_REGEX =
            Regex("""https?://[^"'\s<>\\]+\.(?:m3u8|mp4)(?:\?[^"'\s<>\\]*)?""", RegexOption.IGNORE_CASE)
        private val WEBVIEW_STREAM_REGEX = Regex(
            """(?i)^https?://(?:[^/]+\.)?javtiful\.com/playback/token=|^https?://(?![^?#]*(?:_preview|/videos/previews/|/previews/|shorts\.avtik\.com|fozekikikiminu|doppiocdn|ohmycams|strpst|preroll))[^?#]+\.(?:m3u8|mp4)(?:[?#]|$)"""
        )

        private val WATCH_VIDEO_ID_REGEX = Regex(""""videoId"\s*:\s*(\d+)""")
        private val WATCH_TICKET_REGEX = Regex(""""ticket"\s*:\s*"([^"]+)"""")
        private val WATCH_POSTER_REGEX = Regex(""""videoPoster"\s*:\s*"([^"]+)"""")
        private val URL_VIDEO_ID_REGEX = Regex("""^https?://[^/]+/(?:[a-z]{2}/)?(?:video/)?(\d+)(?:/|-|$)""")
        private val LD_EMBED_URL_REGEX = Regex(""""embedUrl"\s*:\s*"([^"]+)"""")
        private val LD_DURATION_REGEX = Regex(""""duration"\s*:\s*"([^"]+)"""")
        private val META_RUNTIME_REGEX = Regex("""(?i)Runtime:\s*(\d{1,2}:\d{2}(?::\d{2})?)""")
        private val ISO_DURATION_REGEX = Regex("""(?i)PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""")

        private val FC2_REGEX =
            Regex("""(?i)(?<![a-z0-9])fc2[-_\s.]*(?:ppv[-_\s.]*)?(\d{5,9})(?!\d)""")
        private val DATE_CODE_REGEX =
            Regex("""(?<![0-9])(\d{6})[-_](\d{2,4})(?!\d)""")
        private val HEYZO_REGEX =
            Regex("""(?i)(?<![a-z0-9])heyzo[-_\s.]*(\d{3,5})(?!\d)""")
        private val HYPHEN_CODE_REGEX =
            Regex("""(?i)(?<![a-z0-9])([a-z][a-z0-9]{0,7})[-_](\d{2,6})(?!\d)""")
        private val COMPACT_CODE_REGEX =
            Regex("""(?i)(?<![a-z0-9])([a-z]{2,8})(\d{3,6})(?!\d)""")

        private val SKIP_CODE_PREFIXES = setOf(
            "part", "vol", "ep", "episode", "cd", "disc", "disk", "ch", "chapter",
            "season", "year", "ver", "version", "id", "vid", "no", "p", "h", "x",
            "mp", "av", "ac", "aac", "fps", "k", "s", "fc2", "ppv", "heyzo",
            "step", "day", "days", "age", "top"
        )

        private val SKIP_COMPACT_PREFIXES = SKIP_CODE_PREFIXES + setOf(
            "web", "hd", "fhd", "uhd", "mkv", "avi", "dvd", "iso", "raw", "cam",
            "rip", "win", "mac", "utf", "bit", "cpu", "gpu", "eng", "sub", "img",
            "jpg", "png"
        )

        private val TITLE_STOP_WORDS = setOf(
            "the", "and", "for", "with", "from", "that", "this", "are", "was",
            "you", "your", "her", "his", "she", "him", "who", "into", "part",
            "full", "hd", "fhd", "jav", "free", "watch", "online", "video",
            "videos", "thumbnail", "reducing", "mosaic", "uncensored", "censored",
            "javtiful", "preview"
        )

        private val HINDI_LABEL_REGEX =
            Regex("""(?i)(?:^|[^a-z])(hindi|hin|hi[-_]in)(?:$|[^a-z])""")
        private val HINDI_SUB_URL_REGEX =
            Regex("""(?i)(?:[-_.]hi(?:[-_]in)?|hindi)\.(?:srt|vtt)(?:$|\?)""")
        private val RAW_HINDI_SRT_REGEX =
            Regex("""(?i)(?:https?://[^"'\s<>]+|/?subs/[^"'\s<>]+|[^/"'\s<>]+)[-_.](?:hi|hi-in|hindi)\.(?:srt|vtt)(?:\?[^"'\s<>]*)?""")

        private val NON_HINDI_EXACT_LANGS = setOf(
            "en", "eng", "ja", "jp", "jpn", "zh", "zh-cn", "zh-tw", "chi", "zho",
            "ko", "kor", "id", "ind", "vi", "vie", "th", "tha", "ms", "msa", "may",
            "tl", "tgl", "fil", "es", "spa", "fr", "fra", "fre", "de", "deu", "ger",
            "pt", "pt-br", "por", "ru", "rus", "ar", "ara", "it", "ita", "nl", "nld",
            "dut", "tr", "tur", "fa", "fas", "per", "ur", "urd", "bn", "ben", "ta",
            "tam", "te", "tel", "ml", "mal", "kn", "kan", "mr", "mar", "gu", "guj",
            "pa", "pan", "ne", "nep", "si", "sin", "pl", "pol", "uk", "ukr", "cs",
            "ces", "cze", "sv", "swe", "no", "nor", "da", "dan", "fi", "fin", "el",
            "ell", "gre", "he", "iw", "heb", "ro", "ron", "rum", "hu", "hun"
        )

        private val NON_HINDI_LABEL_REGEX = Regex(
            """(?i)(?:^|[^a-z])(eng|english|jpn|japanese|chi|zho|chinese|kor|korean|ind|indonesian|vie|vietnamese|tha|thai|malay|filipino|tagalog|spa|spanish|fra|fre|french|deu|ger|german|por|portuguese|rus|russian|ara|arabic|ita|italian|nld|dut|dutch|tur|turkish|fas|per|persian|farsi|urd|urdu|ben|bengali|tam|tamil|tel|telugu|mal|malayalam|kan|kannada|mar|marathi|guj|gujarati|pan|punjabi|nep|nepali|sin|sinhala|sinhalese|pol|polish|ukr|ukrainian|ces|cze|czech|swe|swedish|nor|norwegian|dan|danish|fin|finnish|ell|gre|greek|heb|hebrew|ron|rum|romanian|hun|hungarian|hinglish)(?:$|[^a-z])"""
        )

        private val NON_HINDI_URL_REGEX = Regex(
            """(?i)[-_./](?:en|eng|english|ja|jp|jpn|zh|zh-cn|zh-tw|chi|ko|kor|id|ind|vi|vie|th|tha|ms|tl|es|spa|fr|fra|de|deu|ger|pt|pt-br|ru|rus|ar|ara|it|tr|ur|bn|ta|te|ml|kn|mr|gu|pa|pl|uk|cs|sv|no|da|fi|el|he|iw|ro|hu)\.(?:srt|vtt|ass|ssa)(?:$|\?)"""
        )

        private val TRIGGER_PLAYER_JS = """
            (function() {
                var tries = 0;
                var pinged = false;
                function trigger() {
                    tries++;
                    var startBtn = document.querySelector('[data-playback-start]');
                    if (startBtn) { try { startBtn.click(); } catch (e) {} }
                    var playBtn = document.querySelector('.plyr__control--overlaid[data-plyr="play"], button[data-plyr="play"]');
                    if (playBtn) { try { playBtn.click(); } catch (e) {} }
                    var v = document.querySelector('video#front-player, .front-player-shell video, video');
                    if (v) {
                        var srcEl = v.querySelector('source');
                        var src = v.currentSrc || v.src || (srcEl ? srcEl.src : '');
                        if (src && (src.indexOf('/playback/token=') !== -1 || src.indexOf('.m3u8') !== -1 || (src.indexOf('.mp4') !== -1 && src.indexOf('_preview') === -1))) {
                            if (!pinged) {
                                pinged = true;
                                try {
                                    fetch(src, { method: 'GET', headers: { 'Range': 'bytes=0-1' }, credentials: 'include' }).catch(function(){});
                                } catch (e) {}
                                try {
                                    v.muted = true;
                                    v.preload = 'auto';
                                    var p = v.play();
                                    if (p && p.catch) p.catch(function(){});
                                } catch (e) {}
                            }
                            return;
                        }
                    }
                    if (tries < 25) {
                        setTimeout(trigger, 400);
                    }
                }
                trigger();
            })();
        """.trimIndent()
    }

    private data class PlaybackConfig(
        val videoId: String,
        val ticket: String
    )

    private data class TitleMatchSpec(
        val queryCandidates: List<String>,
        val matchRegexes: List<Regex>,
        val fallbackTokens: List<String>
    )

    private data class SubtitleCandidate(
        val title: String,
        val url: String,
        val ratingScore: Int,
        val languages: Int,
        val downloads: Int
    )

    private val requestHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/",
            "Accept-Language" to "en-US,en;q=0.9"
        )

    private val imageHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/"
        )

    private val subtitleCatHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$SUBTITLECAT_URL/",
            "Accept-Language" to "en-US,en;q=0.9,hi;q=0.8"
        )

    override val mainPage = mainPageOf(
        // Main & Video Feeds
        "$mainUrl/foryou" to "For You",
        "$mainUrl/videos" to "Latest Videos",
        "$mainUrl/censored" to "Censored",
        "$mainUrl/uncensored" to "Uncensored",
        "$mainUrl/reducing-mosaic" to "Reducing Mosaic",
        "$mainUrl/ai-uncensored" to "AI Uncensored",
        "$mainUrl/trending" to "Popular This Week",
        "$mainUrl/videos?sort=most_viewed" to "Most Viewed",
        "$mainUrl/videos?sort=most_liked" to "Most Liked",
        "$mainUrl/shorts" to "Shorts",

        // Explore Categories
        "$mainUrl/category/big-tits" to "Category: Big Tits",
        "$mainUrl/category/beautiful-girl" to "Category: Beautiful Girl",
        "$mainUrl/category/married-woman" to "Category: Married Woman",
        "$mainUrl/category/amateur" to "Category: Amateur",
        "$mainUrl/category/mature-woman" to "Category: Mature Woman",
        "$mainUrl/category/drama" to "Category: Drama",
        "$mainUrl/category/affair" to "Category: Affair",
        "$mainUrl/category/office-lady" to "Category: Office Lady",

        // Top Studios / Channels
        "$mainUrl/channel/fc2ppv" to "Studio: FC2PPV",
        "$mainUrl/channel/s1-no1-style" to "Studio: S1 NO.1 STYLE",
        "$mainUrl/channel/madonna" to "Studio: Madonna",
        "$mainUrl/channel/moodyz" to "Studio: MOODYZ",
        "$mainUrl/channel/sod-create" to "Studio: SOD Create",
        "$mainUrl/channel/idea-pocket" to "Studio: IDEA POCKET",
        "$mainUrl/channel/attackers" to "Studio: Attackers",
        "$mainUrl/channel/hunter" to "Studio: Hunter",
        "$mainUrl/channel/prestige" to "Studio: PRESTIGE",
        "$mainUrl/channel/venus" to "Studio: Venus",
        "$mainUrl/channel/planet-plus" to "Studio: Planet Plus",
        "$mainUrl/channel/caribbean" to "Studio: Caribbean",

        // Top Actresses
        "$mainUrl/actress/hatano-yui" to "Actress: Hatano Yui",
        "$mainUrl/actress/iioka-kanako" to "Actress: Iioka Kanako",
        "$mainUrl/actress/misono-waka" to "Actress: Misono Waka",
        "$mainUrl/actress/yayoi-mizuki" to "Actress: Yayoi Mizuki",
        "$mainUrl/actress/minatsuki-hikaru" to "Actress: Minatsuki Hikaru",
        "$mainUrl/actress/hanazawa-himari" to "Actress: Hanazawa Himari",
        "$mainUrl/actress/tenma-yui" to "Actress: Tenma Yui",
        "$mainUrl/actress/kuramoto-sumire" to "Actress: Kuramoto Sumire",
        "$mainUrl/actress/kitano-mina" to "Actress: Kitano Mina",
        "$mainUrl/actress/shinoda-yuu" to "Actress: Shinoda Yuu",
        "$mainUrl/actress/yoshine-yuria" to "Actress: Yoshine Yuria",
        "$mainUrl/actress/kashiwagi-konatsu" to "Actress: Kashiwagi Konatsu",
        "$mainUrl/actress/tachibana-mary" to "Actress: Tachibana Mary",
        "$mainUrl/actress/julia" to "Actress: Julia",
        "$mainUrl/actress/hana-himesaki" to "Actress: Hana Himesaki"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val pageUrl = buildPageUrl(request.data, page)
        val doc = app.get(pageUrl, headers = requestHeaders).document

        val isShorts = request.data.contains("/shorts")
        val items = if (isShorts) {
            doc.select("a[href^=\"/shorts/\"]")
                .mapNotNull { it.toShortResult() }
                .distinctBy { it.url }
        } else {
            doc.select("article.video-card:not(.video-card--partner)")
                .mapNotNull { it.toVideoResult() }
                .distinctBy { it.url }
        }

        val hasNext = items.isNotEmpty() && (
            doc.selectFirst("a[rel=\"next\"], a[href*=\"page=${page + 1}\"]") != null ||
                page < 50
            )

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = !isShorts
            ),
            hasNext = hasNext
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val searchUrl = "$mainUrl/search?q=$encoded"
        val doc = app.get(searchUrl, headers = requestHeaders).document

        val videos = doc.select("article.video-card:not(.video-card--partner)")
            .mapNotNull { it.toVideoResult() }
        val shorts = doc.select("a[href^=\"/shorts/\"]")
            .mapNotNull { it.toShortResult() }

        return (videos + shorts).distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val fullUrl = fixUrl(url)
        val doc = app.get(fullUrl, headers = requestHeaders).document

        val title = extractPageTitle(doc)
        val watchConfigData = doc.selectFirst("script#watch-config")?.data().orEmpty()

        val poster = doc.selectFirst("meta[property=\"og:image\"]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("video#front-player")?.attr("poster")
                ?.takeIf { it.isNotBlank() }
            ?: WATCH_POSTER_REGEX.find(watchConfigData)?.groupValues?.getOrNull(1)
                ?.replace("\\/", "/")
                ?.takeIf { it.isNotBlank() }

        val plot = doc.selectFirst("meta[property=\"og:description\"]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=\"description\"]")?.attr("content")
                ?.takeIf { it.isNotBlank() }

        val tags = buildList {
            doc.select("div.watch-meta a[href^=\"/category/\"], div.watch-meta a[href^=\"/channel/\"]")
                .forEach { add(it.text().trim()) }
            doc.select(
                "div.watch-detail-footer a[href=\"/censored\"], div.watch-detail-footer a[href=\"/uncensored\"], div.watch-detail-footer a[href=\"/reducing-mosaic\"], div.watch-detail-footer a[href=\"/ai-uncensored\"]"
            ).forEach { add(it.text().trim()) }
            doc.select("div.watch-meta button.watch-link-chip")
                .forEach { add(it.text().trim()) }
        }.filter { it.isNotBlank() }.distinct()

        val actors = doc.select("div.watch-meta .watch-actor-list a[href^=\"/actress/\"]")
            .map { el ->
                el.selectFirst("span")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: el.selectFirst("img")?.attr("alt")?.trim()
                        ?.takeIf { it.isNotBlank() }
                    ?: el.text().trim()
            }
            .filter { it.isNotBlank() }
            .distinct()

        val rawDuration = extractVideoDuration(doc)
        val durationMinutes = parseDurationMinutes(rawDuration)

        val recommendations = doc.select("aside.watch-related article.video-card:not(.video-card--partner)")
            .ifEmpty { doc.select("article.video-card:not(.video-card--partner)") }
            .mapNotNull { it.toVideoResult() }
            .filter { it.url != fullUrl }
            .distinctBy { it.url }

        return newMovieLoadResponse(
            name = title,
            url = fullUrl,
            type = TvType.NSFW,
            dataUrl = fullUrl
        ) {
            this.posterUrl = fixUrlNull(poster)
            this.posterHeaders = imageHeaders
            this.plot = plot
            this.tags = tags
            this.duration = durationMinutes
            if (actors.isNotEmpty()) {
                addActors(actors)
            }
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val fullUrl = fixUrl(data)
        val response = app.get(fullUrl, headers = requestHeaders)
        val doc = response.document
        val pageCookies = response.cookies
        val cookieHeader = pageCookies.toCookieHeader()

        val pageTitle = extractPageTitle(doc)
        val seenUrls = mutableSetOf<String>()
        val seenSubs = mutableSetOf<String>()
        var found = false

        // Strictly allow Hindi subtitles only and block English / other languages from extractors
        val hindiOnlySubtitleCallback: (SubtitleFile) -> Unit = { sub ->
            if (isHindiSubtitle(sub)) {
                val subKey = sub.url.trim()
                if (subKey.isNotEmpty() && seenSubs.add(subKey)) {
                    subtitleCallback(sub)
                }
            }
        }

        // 1. Fetch matching Hindi-only subtitles from SubtitleCat
        fetchSubtitleCatHindiSubs(pageTitle, fullUrl, seenSubs, subtitleCallback)

        // 2. Direct POST /video/{videoId}/playback API using watch-config ticket (fast path)
        val playbackConfig = extractPlaybackConfig(doc, fullUrl)
        if (playbackConfig != null) {
            if (fetchPlaybackApiSources(playbackConfig, fullUrl, pageCookies, seenUrls, callback)) {
                found = true
            }
        }

        // 3. Direct main-player HTML fallback (if tokenized URL is already embedded in DOM)
        if (!found && extractFullLinksFromDoc(doc, fullUrl, cookieHeader, seenUrls, callback, isEmbedPage = false)) {
            found = true
        }

        // 4. Embed page check (/embed/{videoId}) with ticket API + DOM fallback
        val embedUrl = extractEmbedUrl(doc)
        if (!found && embedUrl != null) {
            try {
                val embedRes = app.get(
                    embedUrl,
                    headers = requestHeaders + mapOf("Referer" to fullUrl),
                    cookies = pageCookies
                )
                val mergedCookies = pageCookies + embedRes.cookies
                val mergedCookieHeader = mergedCookies.toCookieHeader()

                val embedConfig = extractPlaybackConfig(embedRes.document, embedUrl)
                if (embedConfig != null &&
                    fetchPlaybackApiSources(embedConfig, embedUrl, mergedCookies, seenUrls, callback)
                ) {
                    found = true
                } else if (extractFullLinksFromDoc(
                        embedRes.document,
                        embedUrl,
                        mergedCookieHeader,
                        seenUrls,
                        callback,
                        isEmbedPage = true
                    )
                ) {
                    found = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to WebView fallback below
            }
        }

        // 5. WebView fallback (only if Cloudflare/JS blocks the direct POST API)
        if (!found) {
            if (resolveFullStreamViaWebView(fullUrl, fullUrl, pageCookies, seenUrls, callback)) {
                found = true
            } else if (embedUrl != null && resolveFullStreamViaWebView(embedUrl, fullUrl, pageCookies, seenUrls, callback)) {
                found = true
            }
        }

        // 6. External iframe fallback (skip own /embed/ and ad domains)
        if (!found) {
            doc.select("iframe[src]").forEach { iframe ->
                val iframeUrl = fixUrlNull(iframe.attr("src")) ?: return@forEach
                if (iframeUrl.contains("javtiful.com/embed/", ignoreCase = true) ||
                    iframeUrl.contains("ads", ignoreCase = true) ||
                    iframeUrl.contains("fozekikikiminu", ignoreCase = true)
                ) {
                    return@forEach
                }
                if (loadExtractor(iframeUrl, fullUrl, hindiOnlySubtitleCallback, callback)) {
                    found = true
                }
            }
        }

        return found
    }

    private suspend fun fetchPlaybackApiSources(
        config: PlaybackConfig,
        referer: String,
        baseCookies: Map<String, String>,
        seenUrls: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val playbackApiUrl = "$mainUrl/video/${config.videoId}/playback"
        val playbackHeaders = requestHeaders + mapOf(
            "Referer" to referer,
            "Origin" to mainUrl,
            "Accept" to "application/json, text/plain, */*",
            "X-Requested-With" to "XMLHttpRequest"
        )

        return try {
            val res = app.post(
                url = playbackApiUrl,
                headers = playbackHeaders,
                cookies = baseCookies,
                data = mapOf("ticket" to config.ticket)
            )
            val bodyText = res.text.trim()
            if (res.code != 200 || !bodyText.startsWith("{")) return false

            val json = JSONObject(bodyText)
            if (!json.optBoolean("success", false)) return false

            val sources = json.optJSONArray("sources") ?: return false
            if (sources.length() == 0) return false

            val defaultQuality = json.optInt("defaultQuality", 0)
            val mergedCookieHeader = (baseCookies + res.cookies).toCookieHeader()
            var found = false

            for (i in 0 until sources.length()) {
                val item = sources.optJSONObject(i) ?: continue
                val rawSrc = item.optString("src").trim()
                val streamUrl = fixUrlNull(rawSrc) ?: continue
                if (!isPlaybackStreamUrl(streamUrl)) continue

                val mimeType = item.optString("type").trim()
                val size = item.optInt("size", 0)
                val rawLabel = item.optString("label").trim()
                val isHls = streamUrl.contains(".m3u8", ignoreCase = true) ||
                    mimeType.contains("mpegurl", ignoreCase = true) ||
                    mimeType.contains("hls", ignoreCase = true)

                val label = when {
                    rawLabel.isNotBlank() -> rawLabel
                    size > 0 -> "${size}p"
                    isHls -> "HLS"
                    sources.length() == 1 && defaultQuality > 0 -> "${defaultQuality}p"
                    else -> "Full"
                }

                val qualityValue = parseQuality(rawLabel.ifBlank { if (size > 0) size.toString() else "" })
                    .let { q ->
                        if (q == Qualities.Unknown.value && sources.length() == 1 && defaultQuality > 0) {
                            parseQuality(defaultQuality.toString())
                        } else {
                            q
                        }
                    }

                if (emitDirectLink(
                        url = streamUrl,
                        label = label,
                        referer = referer,
                        cookieHeader = mergedCookieHeader,
                        seen = seenUrls,
                        callback = callback,
                        isHlsOverride = isHls,
                        qualityOverride = qualityValue
                    )
                ) {
                    found = true
                }
            }

            found
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun extractPlaybackConfig(doc: Document, pageUrl: String): PlaybackConfig? {
        val raw = doc.selectFirst("script#watch-config")?.data()?.trim().orEmpty()
        var videoId: String? = null
        var ticket: String? = null

        if (raw.isNotEmpty()) {
            try {
                val obj = JSONObject(raw)
                val idVal = obj.optString("videoId").trim()
                if (idVal.isNotEmpty() && idVal != "0" && idVal != "null") {
                    videoId = idVal
                }
                val playbackObj = obj.optJSONObject("playback")
                val ticketVal = playbackObj?.optString("ticket")?.trim().orEmpty()
                if (ticketVal.isNotEmpty()) {
                    ticket = ticketVal
                }
            } catch (_: Exception) {
                // Fall back to regex extraction below
            }

            if (videoId.isNullOrBlank()) {
                videoId = WATCH_VIDEO_ID_REGEX.find(raw)?.groupValues?.getOrNull(1)
            }
            if (ticket.isNullOrBlank()) {
                ticket = WATCH_TICKET_REGEX.find(raw)?.groupValues?.getOrNull(1)
            }
        }

        if (videoId.isNullOrBlank()) {
            videoId = URL_VIDEO_ID_REGEX.find(pageUrl)?.groupValues?.getOrNull(1)
        }

        return if (!videoId.isNullOrBlank() && !ticket.isNullOrBlank()) {
            PlaybackConfig(videoId = videoId, ticket = ticket)
        } else {
            null
        }
    }

    private suspend fun extractFullLinksFromDoc(
        doc: Document,
        referer: String,
        cookieHeader: String?,
        seenUrls: MutableSet<String>,
        callback: (ExtractorLink) -> Unit,
        isEmbedPage: Boolean
    ): Boolean {
        var found = false

        val videoSelector = if (isEmbedPage) {
            "video source[src], video[src]"
        } else {
            ".front-player-shell video source[src], .front-player-shell video[src], video#front-player source[src], video#front-player[src]"
        }

        doc.select(videoSelector).forEach { el ->
            val src = fixUrlNull(el.attr("src")) ?: return@forEach
            if (!isPlaybackStreamUrl(src)) return@forEach
            val rawQuality = el.attr("size")
                .ifBlank { el.attr("label") }
                .ifBlank { el.attr("data-quality") }
            val label = when {
                rawQuality.isNotBlank() && rawQuality.all { it.isDigit() } -> "${rawQuality}p"
                rawQuality.isNotBlank() -> rawQuality
                src.contains(".m3u8", ignoreCase = true) -> "HLS"
                else -> "Full"
            }
            if (emitDirectLink(src, label, referer, cookieHeader, seenUrls, callback)) {
                found = true
            }
        }

        val cleanDoc = doc.clone()
        cleanDoc.select("aside.watch-related, .watch-video-group, article.video-card").remove()
        cleanDoc.select("[data-front-video-preview-src]").removeAttr("data-front-video-preview-src")
        val cleanHtml = cleanDoc.html().replace("\\/", "/").replace("\\u0026", "&")

        PLAYBACK_TOKEN_REGEX.findAll(cleanHtml).forEach { match ->
            val streamUrl = fixUrlNull(match.value) ?: return@forEach
            if (isPlaybackStreamUrl(streamUrl)) {
                if (emitDirectLink(streamUrl, "Full", referer, cookieHeader, seenUrls, callback)) {
                    found = true
                }
            }
        }

        if (!found) {
            MEDIA_URL_REGEX.findAll(cleanHtml).map { it.value }.distinct().forEach { streamUrl ->
                if (!isPlaybackStreamUrl(streamUrl)) return@forEach
                val label = when {
                    streamUrl.contains("2160") || streamUrl.contains("4k", ignoreCase = true) -> "4K"
                    streamUrl.contains("1080") -> "1080p"
                    streamUrl.contains("720") -> "720p"
                    streamUrl.contains("480") -> "480p"
                    streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                    else -> "Full"
                }
                if (emitDirectLink(streamUrl, label, referer, cookieHeader, seenUrls, callback)) {
                    found = true
                }
            }
        }

        return found
    }

    private suspend fun resolveFullStreamViaWebView(
        targetUrl: String,
        referer: String,
        pageCookies: Map<String, String>,
        seenUrls: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        return try {
            val resolver = WebViewResolver(
                interceptUrl = WEBVIEW_STREAM_REGEX,
                useOkhttp = false,
                script = TRIGGER_PLAYER_JS,
                timeout = 30_000L
            )

            val res = app.get(
                targetUrl,
                headers = requestHeaders + mapOf("Referer" to referer),
                cookies = pageCookies,
                timeout = 35L,
                interceptor = resolver
            )

            val finalUrl: String
            val contentType: String
            val webViewCookie: String?
            val webViewReferer: String
            try {
                finalUrl = res.url
                contentType = res.headers["Content-Type"].orEmpty().lowercase()
                webViewCookie = res.okhttpResponse.request.header("Cookie")
                webViewReferer = res.okhttpResponse.request.header("Referer").orEmpty().ifBlank { targetUrl }
            } finally {
                try {
                    res.okhttpResponse.close()
                } catch (_: Exception) {
                }
            }

            val isValidStream = !isPreviewUrl(finalUrl) &&
                !contentType.contains("text/html") && (
                isPlaybackStreamUrl(finalUrl) ||
                    contentType.contains("video/") ||
                    contentType.contains("mpegurl")
                )

            if (!isValidStream) return false

            val mergedCookie = mergeCookieHeaders(pageCookies.toCookieHeader(), webViewCookie)
            val isHls = finalUrl.contains(".m3u8", ignoreCase = true) || contentType.contains("mpegurl")
            val label = if (isHls) "HLS" else "Full"
            emitDirectLink(
                url = finalUrl,
                label = label,
                referer = webViewReferer,
                cookieHeader = mergedCookie,
                seen = seenUrls,
                callback = callback,
                isHlsOverride = isHls
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun extractEmbedUrl(doc: Document): String? {
        doc.select("script[type=\"application/ld+json\"]").forEach { script ->
            LD_EMBED_URL_REGEX.find(script.data())?.groupValues?.getOrNull(1)
                ?.replace("\\/", "/")
                ?.takeIf { it.isNotBlank() }
                ?.let { return fixUrl(it) }
        }
        val watchConfigData = doc.selectFirst("script#watch-config")?.data().orEmpty()
        val videoId = WATCH_VIDEO_ID_REGEX.find(watchConfigData)?.groupValues?.getOrNull(1)
        return videoId?.let { "$mainUrl/embed/$it" }
    }

    private fun extractVideoDuration(doc: Document): String? {
        doc.select("script[type=\"application/ld+json\"]").forEach { script ->
            LD_DURATION_REGEX.find(script.data())?.groupValues?.getOrNull(1)
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        val metaDesc = doc.selectFirst("meta[name=\"description\"]")?.attr("content").orEmpty()
        META_RUNTIME_REGEX.find(metaDesc)?.groupValues?.getOrNull(1)?.let { return it }
        return doc.selectFirst("meta[property=\"video:duration\"]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
    }

    private fun isPlaybackStreamUrl(url: String): Boolean {
        if (!url.startsWith("http") || isPreviewUrl(url)) return false
        val pathOnly = url.substringBefore("?").substringBefore("#")
        return url.contains("/playback/token=", ignoreCase = true) ||
            pathOnly.endsWith(".m3u8", ignoreCase = true) ||
            pathOnly.endsWith(".mp4", ignoreCase = true)
    }

    private fun isPreviewUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("_preview") ||
            lower.contains("preview.mp4") ||
            lower.contains("/videos/previews/") ||
            lower.contains("/previews/") ||
            lower.contains("shorts.avtik.com") ||
            lower.contains("fozekikikiminu") ||
            lower.contains("doppiocdn") ||
            lower.contains("ohmycams") ||
            lower.contains("strpst") ||
            lower.contains("preroll")
    }

    private fun Map<String, String>.toCookieHeader(): String? {
        if (isEmpty()) return null
        return entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun mergeCookieHeaders(vararg sources: String?): String? {
        val merged = LinkedHashMap<String, String>()
        sources.forEach { raw ->
            raw?.split(";")?.forEach { pair ->
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    merged[trimmed.substring(0, eq).trim()] = trimmed.substring(eq + 1).trim()
                }
            }
        }
        if (merged.isEmpty()) return null
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private suspend fun fetchSubtitleCatHindiSubs(
        title: String,
        pageUrl: String,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val spec = extractTitleMatchSpec(title, pageUrl) ?: return
        val matchedCandidates = LinkedHashMap<String, SubtitleCandidate>()

        for (query in spec.queryCandidates) {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "$SUBTITLECAT_URL/index.php?search=$encodedQuery"
            val doc = safeGetDocument(searchUrl) ?: continue

            doc.select("table.sub-table tbody tr").forEach { row ->
                val anchor = row.selectFirst("td a[href]") ?: return@forEach
                val rawHref = anchor.attr("href").trim()
                if (!isSafeSubtitleCatHref(rawHref)) return@forEach

                val rowTitle = anchor.ownText().trim()
                    .ifBlank { anchor.text().trim() }
                if (rowTitle.isBlank() || !matchesSubtitleTitle(rowTitle, spec)) return@forEach

                val detailUrl = resolveSubtitleCatUrl(rawHref, "$SUBTITLECAT_URL/") ?: return@forEach
                if (matchedCandidates.containsKey(detailUrl)) return@forEach

                val starTitle = row.selectFirst("td.sub-table__stars span[title]")
                    ?.attr("title")
                    ?.lowercase()
                    .orEmpty()
                val ratingScore = when {
                    starTitle.contains("good") -> 1
                    starTitle.contains("bad") -> -1
                    else -> 0
                }

                val metrics = row.select("td.sub-table__metric")
                val downloads = parseMetricInt(metrics.getOrNull(1))
                val languages = parseMetricInt(metrics.getOrNull(2))

                matchedCandidates[detailUrl] = SubtitleCandidate(
                    title = rowTitle,
                    url = detailUrl,
                    ratingScore = ratingScore,
                    languages = languages,
                    downloads = downloads
                )
            }

            if (matchedCandidates.size >= 5) break
        }

        if (matchedCandidates.isEmpty()) return

        val ranked = matchedCandidates.values.sortedWith(
            compareByDescending<SubtitleCandidate> { it.ratingScore }
                .thenByDescending { it.languages }
                .thenByDescending { it.downloads }
        ).take(5)

        var emittedCount = 0
        for (candidate in ranked) {
            if (emittedCount >= 3) break
            val hindiUrls = extractHindiSrtUrls(candidate.url)
            for (srtUrl in hindiUrls) {
                if (emittedCount >= 3) break
                if (!seenSubs.contains(srtUrl) && isValidHindiSrt(srtUrl, candidate.url)) {
                    seenSubs.add(srtUrl)
                    val shortTitle = candidate.title
                        .replace("(Transub.cc)", "", ignoreCase = true)
                        .trim()
                        .take(28)
                    val label = if (emittedCount == 0) {
                        "Hindi"
                    } else {
                        "Hindi ($shortTitle)"
                    }
                    subtitleCallback(newSubtitleFile(lang = label, url = srtUrl))
                    emittedCount++
                    break
                }
            }
        }
    }

    private suspend fun extractHindiSrtUrls(detailUrl: String): List<String> {
        val found = LinkedHashSet<String>()

        try {
            val res = app.get(detailUrl, headers = subtitleCatHeaders)
            if (res.code == 200) {
                val doc = res.document
                val rawHtml = res.text.replace("\\/", "/")

                doc.select("a[href]").forEach { anchor ->
                    val href = anchor.attr("href").trim()
                    if (href.isBlank()) return@forEach

                    val resolved = resolveSubtitleCatUrl(href, detailUrl) ?: return@forEach
                    if (NON_HINDI_URL_REGEX.containsMatchIn(resolved)) return@forEach

                    val isSrtLike = href.substringBefore("?").endsWith(".srt", ignoreCase = true) ||
                        href.substringBefore("?").endsWith(".vtt", ignoreCase = true)
                    if (!isSrtLike) return@forEach

                    val contextText = listOfNotNull(
                        anchor.text(),
                        anchor.attr("title"),
                        anchor.attr("aria-label"),
                        anchor.parent()?.text()
                    ).joinToString(" ").lowercase()

                    val hrefMatchesHindi = HINDI_SUB_URL_REGEX.containsMatchIn(resolved)
                    val labelMatchesHindi = HINDI_LABEL_REGEX.containsMatchIn(contextText) &&
                        !NON_HINDI_LABEL_REGEX.containsMatchIn(contextText)

                    if (hrefMatchesHindi || labelMatchesHindi) {
                        found.add(resolved)
                    }
                }

                RAW_HINDI_SRT_REGEX.findAll(rawHtml).forEach { match ->
                    val resolved = resolveSubtitleCatUrl(match.value, detailUrl) ?: return@forEach
                    if (!NON_HINDI_URL_REGEX.containsMatchIn(resolved)) {
                        found.add(resolved)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }

        if (detailUrl.endsWith(".html", ignoreCase = true)) {
            found.add(detailUrl.dropLast(5) + "-hi.srt")
        }

        return found.take(3)
    }

    private suspend fun isValidHindiSrt(subUrl: String, referer: String): Boolean {
        return try {
            val res = app.get(
                subUrl,
                headers = subtitleCatHeaders + mapOf("Referer" to referer)
            )
            if (res.code != 200) return false
            val contentType = res.headers["Content-Type"].orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) return false

            val text = res.text
            if (!text.contains("-->")) return false
            text.any { it in '\u0900'..'\u097F' }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun safeGetDocument(url: String): Document? {
        return try {
            app.get(url, headers = subtitleCatHeaders).document
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTitleMatchSpec(title: String, pageUrl: String): TitleMatchSpec? {
        val urlPath = if (pageUrl.contains("/shorts/")) {
            ""
        } else {
            pageUrl.substringAfter(mainUrl)
                .substringBefore("?")
                .replace("/", " ")
        }

        for (source in listOf(title, urlPath)) {
            if (source.isBlank()) continue

            FC2_REGEX.find(source)?.let { match ->
                val rawNum = match.groupValues[1]
                val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                return TitleMatchSpec(
                    queryCandidates = listOf("FC2-PPV-$rawNum", "FC2PPV-$rawNum"),
                    matchRegexes = listOf(
                        Regex("""(?i)(?<![a-z0-9])fc2[-_\s.]*(?:ppv[-_\s.]*)?0*${Regex.escape(numNoZero)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            DATE_CODE_REGEX.find(source)?.let { match ->
                val p1 = match.groupValues[1]
                val p2 = match.groupValues[2]
                return TitleMatchSpec(
                    queryCandidates = listOf("$p1-$p2", "${p1}_$p2"),
                    matchRegexes = listOf(
                        Regex("""(?<![0-9])${Regex.escape(p1)}[-_\s.]*${Regex.escape(p2)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            HEYZO_REGEX.find(source)?.let { match ->
                val rawNum = match.groupValues[1]
                val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                return TitleMatchSpec(
                    queryCandidates = listOf("HEYZO-$rawNum", "HEYZO $rawNum"),
                    matchRegexes = listOf(
                        Regex("""(?i)(?<![a-z0-9])heyzo[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            HYPHEN_CODE_REGEX.findAll(source).forEach { match ->
                val prefix = match.groupValues[1].uppercase()
                val rawNum = match.groupValues[2]
                if (prefix.lowercase() !in SKIP_CODE_PREFIXES) {
                    val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                    return TitleMatchSpec(
                        queryCandidates = listOf("$prefix-$rawNum", "$prefix$rawNum"),
                        matchRegexes = listOf(
                            Regex("""(?i)(?<![a-z0-9])${Regex.escape(prefix)}[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                        ),
                        fallbackTokens = emptyList()
                    )
                }
            }

            COMPACT_CODE_REGEX.findAll(source).forEach { match ->
                val prefix = match.groupValues[1].uppercase()
                val rawNum = match.groupValues[2]
                if (prefix.lowercase() !in SKIP_COMPACT_PREFIXES) {
                    val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                    return TitleMatchSpec(
                        queryCandidates = listOf("$prefix-$rawNum", "$prefix$rawNum"),
                        matchRegexes = listOf(
                            Regex("""(?i)(?<![a-z0-9])${Regex.escape(prefix)}[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                        ),
                        fallbackTokens = emptyList()
                    )
                }
            }
        }

        val cleanedTokens = title
            .replace(Regex("""\[[^\]]*\]|\{[^}]*\}"""), " ")
            .replace(Regex("""(?i)\b(reducing\s+mosaic|ai\s+uncensored|uncensored|censored)\b"""), " ")
            .lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 && it !in TITLE_STOP_WORDS }
            .distinct()

        if (cleanedTokens.isEmpty()) return null

        val queryText = cleanedTokens.take(6).joinToString(" ")
        return TitleMatchSpec(
            queryCandidates = listOf(queryText),
            matchRegexes = emptyList(),
            fallbackTokens = cleanedTokens.take(6)
        )
    }

    private fun matchesSubtitleTitle(rowTitle: String, spec: TitleMatchSpec): Boolean {
        if (spec.matchRegexes.isNotEmpty()) {
            return spec.matchRegexes.any { it.containsMatchIn(rowTitle) }
        }
        val tokens = spec.fallbackTokens
        if (tokens.isEmpty()) return false

        val rowTokens = rowTitle.lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 }
            .toSet()

        if (tokens.size == 1) return tokens.first() in rowTokens
        val hitCount = tokens.count { it in rowTokens }
        return hitCount >= ((tokens.size * 3 + 4) / 5).coerceAtLeast(2)
    }

    private fun isSafeSubtitleCatHref(href: String): Boolean {
        val lower = href.lowercase()
        if (!lower.contains("subs/") || !lower.endsWith(".html")) return false
        return !lower.contains("%3c") &&
            !lower.contains("%3e") &&
            !lower.contains("<") &&
            !lower.contains(">") &&
            !lower.contains("\"") &&
            !lower.contains("onload") &&
            !lower.contains("javascript:") &&
            !lower.contains("script")
    }

    private fun resolveSubtitleCatUrl(rawHref: String, basePageUrl: String): String? {
        val cleaned = rawHref.trim()
            .replace("\\/", "/")
            .replace(" ", "%20")
            .replace("[", "%5B")
            .replace("]", "%5D")
            .replace("{", "%7B")
            .replace("}", "%7D")
        if (cleaned.isBlank() || cleaned.startsWith("javascript:", ignoreCase = true)) return null

        return when {
            cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "$SUBTITLECAT_URL$cleaned"
            cleaned.startsWith("subs/", ignoreCase = true) -> "$SUBTITLECAT_URL/$cleaned"
            else -> "${basePageUrl.substringBeforeLast('/')}/${cleaned.removePrefix("./")}"
        }
    }

    private fun parseMetricInt(cell: Element?): Int {
        val raw = cell?.selectFirst("span.sub-table__metric-value")?.ownText()
            ?: cell?.selectFirst("span.sub-table__metric-value")?.text()
            ?: cell?.text()
            ?: return 0
        return Regex("""\d+""").find(raw.replace(",", ""))?.value?.toIntOrNull() ?: 0
    }

    private fun isHindiSubtitle(sub: SubtitleFile): Boolean {
        val langNorm = sub.lang.trim().lowercase()
        val urlNorm = sub.url.trim().lowercase()
        if (langNorm.isBlank() || urlNorm.isBlank()) return false

        if (NON_HINDI_URL_REGEX.containsMatchIn(urlNorm)) return false
        if (langNorm in NON_HINDI_EXACT_LANGS) return false
        if (NON_HINDI_LABEL_REGEX.containsMatchIn(langNorm)) return false

        return langNorm == "hi" ||
            langNorm == "hin" ||
            langNorm == "hi-in" ||
            langNorm == "hi_in" ||
            langNorm == "hindi" ||
            langNorm.contains("हिन्दी") ||
            langNorm.contains("हिंदी") ||
            HINDI_LABEL_REGEX.containsMatchIn(langNorm)
    }

    private fun extractPageTitle(doc: Document): String {
        return doc.selectFirst("h1#watch-video-title, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=\"og:title\"]")?.attr("content")
                ?.substringBeforeLast("| Javtiful")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: doc.title().substringBefore("|").trim().ifBlank { "Javtiful Video" }
    }

    private suspend fun emitDirectLink(
        url: String,
        label: String,
        referer: String,
        cookieHeader: String?,
        seen: MutableSet<String>,
        callback: (ExtractorLink) -> Unit,
        isHlsOverride: Boolean? = null,
        qualityOverride: Int? = null
    ): Boolean {
        if (!url.startsWith("http") || isPreviewUrl(url) || !seen.add(url)) return false
        val isHls = isHlsOverride ?: url.contains(".m3u8", ignoreCase = true)
        val linkHeaders = buildMap {
            put("User-Agent", USER_AGENT)
            put("Referer", referer)
            put("Origin", mainUrl)
            put("Accept", "*/*")
            if (!cookieHeader.isNullOrBlank()) {
                put("Cookie", cookieHeader)
            }
        }
        callback.invoke(
            newExtractorLink(
                source = name,
                name = "$name ($label)",
                url = url,
                type = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = referer
                this.quality = qualityOverride ?: parseQuality(label)
                this.headers = linkHeaders
            }
        )
        return true
    }

    private fun Element.toVideoResult(): SearchResponse? {
        val anchor = selectFirst("a.video-card__thumbnail")
            ?: selectFirst("a.video-card__title")
            ?: return null

        val href = anchor.attr("href").trim()
        if (href.isBlank() || (href.startsWith("http") && !href.contains("javtiful.com"))) {
            return null
        }

        val title = selectFirst("a.video-card__title")
            ?.let { it.attr("title").ifBlank { it.text() } }
            ?.trim()
            ?.ifBlank { anchor.attr("title").trim() }
            ?: return null

        val img = selectFirst("img")
        val rawPoster = img?.attr("data-front-lazy-src")
            ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("data-src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }

        val qualityText = selectFirst("span.video-card__details strong")?.text()?.trim()

        return newMovieSearchResponse(
            name = title,
            url = fixUrl(href),
            type = TvType.NSFW
        ) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = imageHeaders
            this.quality = parseSearchQuality(qualityText)
        }
    }

    private fun Element.toShortResult(): SearchResponse? {
        val href = attr("href").trim()
        if (href.isBlank() || !href.startsWith("/shorts/")) return null

        val title = attr("aria-label").trim()
            .ifBlank { selectFirst("img")?.attr("alt")?.trim().orEmpty() }
            .ifBlank { return null }

        val img = selectFirst("img")
        val rawPoster = img?.attr("data-front-lazy-src")
            ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("data-src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }

        return newMovieSearchResponse(
            name = title,
            url = fixUrl(href),
            type = TvType.NSFW
        ) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = imageHeaders
        }
    }

    private fun buildPageUrl(baseUrl: String, page: Int): String {
        if (page <= 1) return baseUrl
        return if (baseUrl.contains("?")) "$baseUrl&page=$page" else "$baseUrl?page=$page"
    }

    private fun parseSearchQuality(raw: String?): SearchQuality? {
        val q = raw?.uppercase().orEmpty()
        return when {
            q.contains("4K") || q.contains("2160") || q.contains("FHD") ||
                q.contains("1080") || q.contains("HD") || q.contains("720") -> SearchQuality.HD
            q.contains("SD") || q.contains("480") -> SearchQuality.SD
            else -> null
        }
    }

    private fun parseQuality(raw: String?): Int {
        val q = raw?.uppercase().orEmpty()
        return when {
            q.contains("4K") || q.contains("2160") -> Qualities.P2160.value
            q.contains("FHD") || q.contains("1080") -> Qualities.P1080.value
            q.contains("HD") || q.contains("720") -> Qualities.P720.value
            q.contains("480") || q.contains("SD") -> Qualities.P480.value
            q.contains("360") -> Qualities.P360.value
            else -> Qualities.Unknown.value
        }
    }

    private fun parseDurationMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null

        val isoMatch = ISO_DURATION_REGEX.matchEntire(raw.trim())
        if (isoMatch != null) {
            val h = isoMatch.groupValues[1].toIntOrNull() ?: 0
            val m = isoMatch.groupValues[2].toIntOrNull() ?: 0
            val s = isoMatch.groupValues[3].toIntOrNull() ?: 0
            val totalSeconds = h * 3600 + m * 60 + s
            return if (totalSeconds > 0) totalSeconds / 60 else null
        }

        val clockMatch = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?""").find(raw)
        if (clockMatch != null) {
            val first = clockMatch.groupValues[1].toIntOrNull() ?: return null
            val second = clockMatch.groupValues[2].toIntOrNull() ?: return null
            val third = clockMatch.groupValues[3]
            return if (third.isNotEmpty()) first * 60 + second else first
        }

        val seconds = raw.trim().toIntOrNull()
        return if (seconds != null && seconds > 0) seconds / 60 else null
    }
}

