package com.sturdyfishstick

import android.util.Base64
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

class HentaiFoxProvider : MainAPI() {
    override var mainUrl = "https://hentaifox.tv"
    override var name = "HentaiFox"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val NH_ORIGIN = "https://nhplayer.com"
        private const val NH_REFERER = "https://nhplayer.com/"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"

        private val MEDIA_REGEX = Regex(
            """(?:https?:)?//[^"'\s<>\\|]+\.(?:m3u8|mp4)(?:\?[^"'\s<>\\|]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val RELATIVE_MEDIA_REGEX = Regex(
            """(?:file|src|source|url|video_url)\s*["']?\s*[:=]\s*["']([^"'|]+\.(?:m3u8|mp4)(?:\?[^"'|]*)?)["']""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_V_REGEX = Regex(
            """(?:https?:)?//(?:www\.)?nhplayer\.com/(?:v|e)/[A-Za-z0-9_-]+/?""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_PHP_REGEX = Regex(
            """(?:https?:)?//(?:www\.)?nhplayer\.com/player\.php\?[^"'\s<>\\]+""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_REL_PHP_REGEX = Regex(
            """(?:/|\b)player\.php\?[^"'\s<>\\]+""",
            RegexOption.IGNORE_CASE
        )
        private val ATOB_REGEX = Regex(
            """atob\s*\(\s*["']([A-Za-z0-9+/=_\-]+)["']\s*\)""",
            RegexOption.IGNORE_CASE
        )
    }

    private val requestHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/"
        )

    override val mainPage = mainPageOf(
        "$mainUrl/" to "Recent Upload",
        "$mainUrl/series/" to "Series"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            val sep = if (request.data.contains("?")) "&" else "?"
            "${request.data}${sep}page=$page"
        }

        val doc = app.get(url, headers = requestHeaders).document
        val isSeries = request.data.contains("/series/", ignoreCase = true)

        val videoItems = doc.select("div.sub_overview a.a_item").mapNotNull { it.toSearchResult() }
        val items = if (isSeries) {
            videoItems.ifEmpty { doc.extractSeriesItems() }
        } else {
            videoItems
        }

        val hasNext = doc.select("ul.pagination li.page-item:not(.disabled) a.page-link")
            .any { it.text().trim().equals("Next", ignoreCase = true) }

        return newHomePageResponse(
            list = listOf(HomePageList(request.name, items)),
            hasNext = hasNext
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val rawHref = attr("href").trim()
        if (rawHref.isBlank() || !rawHref.contains("/video/", ignoreCase = true)) return null

        val title = selectFirst("div.video_title")?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: return null

        val href = fixUrl(rawHref)
        val posterUrl = fixUrlNull(selectFirst("div.video_cover img")?.extractImageUrl())

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = requestHeaders
        }
    }

    private fun Document.extractSeriesItems(): List<SearchResponse> {
        return select("a[href*=/series/]")
            .filterNot { it.isNavOrFooter() }
            .mapNotNull { el ->
                val rawHref = el.attr("href").trim()
                if (rawHref.isBlank() || rawHref.startsWith("#")) return@mapNotNull null

                val href = fixUrl(rawHref)
                if (!href.startsWith(mainUrl, ignoreCase = true)) return@mapNotNull null
                if (href.contains("?page=", ignoreCase = true)) return@mapNotNull null

                val cleanPath = href
                    .substringAfter("://")
                    .substringAfter("/", "")
                    .substringBefore("?")
                    .substringBefore("#")
                    .trim('/')
                    .lowercase()

                if (cleanPath.isBlank() || cleanPath == "series") {
                    return@mapNotNull null
                }

                val title = el.selectFirst("div.video_title, .series_title, span.name, h2, h3")
                    ?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: el.text().trim().takeIf { it.isNotBlank() }
                    ?: el.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null

                val poster = fixUrlNull(el.selectFirst("img")?.extractImageUrl())

                newTvSeriesSearchResponse(title, href, TvType.NSFW) {
                    this.posterUrl = poster
                    this.posterHeaders = requestHeaders
                }
            }
            .distinctBy { it.url }
    }

    private fun Element.isNavOrFooter(): Boolean {
        val blockedClasses = setOf("navbar", "footer", "pagination", "sort_area", "offsite")
        val blockedIds = setOf("dropdown_menu", "age-limit-modal")
        return parents().any { parent ->
            parent.id() in blockedIds || parent.classNames().any { it in blockedClasses }
        }
    }

    private fun Element.extractImageUrl(): String? {
        return listOf(
            attr("data-src"),
            attr("data-original"),
            attr("src")
        ).firstOrNull { value ->
            value.isNotBlank() && !value.trim().startsWith("data:", ignoreCase = true)
        }?.trim()
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$mainUrl/search/?q=$encoded"
        val doc = app.get(url, headers = requestHeaders).document
        return doc.select("div.sub_overview a.a_item").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val fixedUrl = fixUrl(url)
        val doc = app.get(fixedUrl, headers = requestHeaders).document

        if (fixedUrl.contains("/series/", ignoreCase = true)) {
            return loadCollection(fixedUrl, doc)
        }

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore(" | HentaiFox")
            ?.substringBefore(" - HentaiFox")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.trim()
            ?: return null

        val rawPoster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("video")?.attr("poster")?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("div.video_cover img")?.extractImageUrl()

        val description = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val recommendations = doc.select("div.sub_overview a.a_item")
            .mapNotNull { it.toSearchResult() }
            .filter { it.url != fixedUrl }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, fixedUrl, TvType.NSFW, fixedUrl) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = requestHeaders
            this.plot = description
            if (recommendations.isNotEmpty()) this.recommendations = recommendations
        }
    }

    private suspend fun loadCollection(fixedUrl: String, doc: Document): LoadResponse? {
        val videoElements = doc.select("div.sub_overview a.a_item")
            .filter { it.attr("href").contains("/video/", ignoreCase = true) }
            .distinctBy { fixUrl(it.attr("href").trim()) }

        val episodes = videoElements.mapIndexedNotNull { index, el ->
            val rawHref = el.attr("href").trim()
            if (rawHref.isBlank()) return@mapIndexedNotNull null

            val epUrl = fixUrl(rawHref)
            val epTitle = el.selectFirst("div.video_title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: "Episode ${index + 1}"
            val epPoster = fixUrlNull(el.selectFirst("div.video_cover img")?.extractImageUrl())

            newEpisode(epUrl) {
                this.name = epTitle
                this.posterUrl = epPoster
                this.episode = index + 1
            }
        }

        if (episodes.isEmpty()) return null

        val rawTitle = doc.selectFirst("h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.substringBefore(" | HentaiFox")
                ?.substringBefore(" - HentaiFox")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: fixedUrl.trimEnd('/').substringAfterLast('/')
                .replace('-', ' ')
                .replaceFirstChar { it.uppercase() }

        val poster = fixUrlNull(
            doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                ?.takeIf { it.isNotBlank() }
        ) ?: episodes.firstOrNull()?.posterUrl

        return newTvSeriesLoadResponse(rawTitle, fixedUrl, TvType.NSFW, episodes) {
            this.posterUrl = poster
            this.posterHeaders = requestHeaders
            this.plot = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val fixedUrl = fixUrl(data)
        val seenLinks = mutableSetOf<String>()
        val seenSubs = mutableSetOf<String>()
        val seenPages = mutableSetOf<String>()
        var found = false

        val response = app.get(fixedUrl, headers = requestHeaders)
        val doc = response.document
        val normalizedHtml = normalizeEscapedText(response.text)

        // 1) Resolve direct nhplayer.com player.php URLs if present on HentaiFox page
        for (match in NH_PLAYER_PHP_REGEX.findAll(normalizedHtml)) {
            val phpUrl = resolveUrl(fixedUrl, match.value) ?: continue
            if (seenPages.add(phpUrl)) {
                if (resolveNHPlayerPhp(phpUrl, NH_REFERER, seenLinks, seenSubs, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        // 2) Resolve nhplayer.com/v/... or /e/... embed pages
        val nhEmbedCandidates = mutableListOf<String>()
        for (el in doc.select("iframe[src], iframe[data-src], iframe[data-litespeed-src], a[href*=nhplayer.com], [data-embed], [data-src]")) {
            listOf(
                el.attr("src"),
                el.attr("data-src"),
                el.attr("data-litespeed-src"),
                el.attr("data-embed"),
                el.attr("href")
            ).forEach { raw ->
                if (raw.contains("nhplayer.com", ignoreCase = true)) {
                    resolveUrl(fixedUrl, raw)?.let { nhEmbedCandidates.add(it) }
                }
            }
        }
        for (match in NH_PLAYER_V_REGEX.findAll(normalizedHtml)) {
            resolveUrl(fixedUrl, match.value)?.let { nhEmbedCandidates.add(it) }
        }

        for (nhUrl in nhEmbedCandidates.distinct()) {
            if (!seenPages.add(nhUrl)) continue
            val ok = if (nhUrl.contains("/player.php", ignoreCase = true)) {
                resolveNHPlayerPhp(nhUrl, NH_REFERER, seenLinks, seenSubs, subtitleCallback, callback)
            } else {
                resolveNHPlayerEmbed(nhUrl, fixedUrl, seenPages, seenLinks, seenSubs, subtitleCallback, callback)
            }
            if (ok) found = true
        }

        // 3) Other iframes fallback
        for (iframe in doc.select("iframe[src], iframe[data-src], iframe[data-litespeed-src]")) {
            val rawIframe = iframe.attr("src")
                .ifBlank { iframe.attr("data-src") }
                .ifBlank { iframe.attr("data-litespeed-src") }
            val fixedIframe = resolveUrl(fixedUrl, rawIframe) ?: continue
            if (isBlockedHost(fixedIframe) || fixedIframe.contains("nhplayer.com", ignoreCase = true)) continue
            if (seenPages.add(fixedIframe)) {
                if (loadExtractor(fixedIframe, fixedUrl, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        // 4) Direct media / packed scripts on HentaiFox page itself
        if (extractMediaFromPage(
                baseUrl = fixedUrl,
                doc = doc,
                normalizedHtml = normalizedHtml,
                referer = fixedUrl,
                origin = mainUrl,
                labelPrefix = name,
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            )
        ) {
            found = true
        }

        return found
    }

    private suspend fun resolveNHPlayerEmbed(
        embedUrl: String,
        pageReferer: String,
        seenPages: MutableSet<String>,
        seenLinks: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        val embedHeaders = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to pageReferer,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )

        val response = runCatching {
            app.get(embedUrl, headers = embedHeaders, allowRedirects = true)
        }.getOrNull() ?: return false

        val finalUrl = response.url.ifBlank { embedUrl }
        if (finalUrl.contains("/player.php", ignoreCase = true) && seenPages.add(finalUrl)) {
            if (resolveNHPlayerPhp(finalUrl, embedUrl, seenLinks, seenSubs, subtitleCallback, callback)) {
                return true
            }
        }

        val doc = response.document
        val normalizedHtml = normalizeEscapedText(response.text)

        val playerPhpUrls = mutableListOf<String>()
        for (el in doc.select("iframe[src], iframe[data-src]")) {
            val raw = el.attr("src").ifBlank { el.attr("data-src") }
            if (raw.contains("player.php", ignoreCase = true)) {
                resolveUrl(finalUrl, raw)?.let { playerPhpUrls.add(it) }
            }
        }
        for (match in NH_PLAYER_PHP_REGEX.findAll(normalizedHtml)) {
            resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
        }
        for (match in NH_PLAYER_REL_PHP_REGEX.findAll(normalizedHtml)) {
            resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
        }

        // Check atob() & packed JS for hidden player.php URLs
        for (atobMatch in ATOB_REGEX.findAll(normalizedHtml)) {
            val decoded = decodeBase64Safe(atobMatch.groupValues[1]) ?: continue
            val normDecoded = normalizeEscapedText(decoded)
            if (normDecoded.contains("player.php", ignoreCase = true)) {
                resolveUrl(finalUrl, normDecoded)?.let { playerPhpUrls.add(it) }
            }
        }
        for (script in doc.select("script")) {
            val data = script.data()
            if (data.contains("eval(function(p,a,c,k,e", ignoreCase = true)) {
                val unpacked = runCatching { getAndUnpack(data) }.getOrNull()?.let { normalizeEscapedText(it) }
                    ?: continue
                for (match in NH_PLAYER_PHP_REGEX.findAll(unpacked)) {
                    resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
                }
                for (match in NH_PLAYER_REL_PHP_REGEX.findAll(unpacked)) {
                    resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
                }
            }
        }

        for (phpUrl in playerPhpUrls.distinct()) {
            if (seenPages.add(phpUrl)) {
                if (resolveNHPlayerPhp(phpUrl, finalUrl, seenLinks, seenSubs, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        // Direct fallback inside /v/... page itself
        if (extractMediaFromPage(
                baseUrl = finalUrl,
                doc = doc,
                normalizedHtml = normalizedHtml,
                referer = NH_REFERER,
                origin = NH_ORIGIN,
                labelPrefix = "$name - NHPlayer",
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            )
        ) {
            found = true
        }

        return found
    }

    private suspend fun resolveNHPlayerPhp(
        playerUrl: String,
        nhReferer: String,
        seenLinks: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val typeParam = extractQueryParam(playerUrl, "type").orEmpty().lowercase()
        val forceM3u8 = typeParam.contains("hls") || typeParam.contains("m3u8")

        // 1) Decode Base64 subtitle parameter `s`
        val subParam = extractQueryParam(playerUrl, "s")
        val decodedSub = decodeBase64Safe(subParam)
        if (!decodedSub.isNullOrBlank()) {
            val subUrl = resolveUrl(NH_REFERER, decodedSub)
            if (subUrl != null && !isBlockedHost(subUrl) && seenSubs.add(subUrl)) {
                subtitleCallback.invoke(newSubtitleFile(inferSubtitleLang(subUrl), subUrl))
            }
        }

        // 2) Fetch player.php HTML first so any signed/tokenized URL emitted by player.php gets priority
        var foundFromHtml = false
        val playerHeaders = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to nhReferer.ifBlank { NH_REFERER },
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )
        val response = runCatching {
            app.get(playerUrl, headers = playerHeaders, allowRedirects = true)
        }.getOrNull()

        if (response != null) {
            val normalizedHtml = normalizeEscapedText(response.text)
            val doc = runCatching { response.document }.getOrElse { Jsoup.parse(response.text, playerUrl) }
            foundFromHtml = extractMediaFromPage(
                baseUrl = response.url.ifBlank { playerUrl },
                doc = doc,
                normalizedHtml = normalizedHtml,
                referer = NH_REFERER,
                origin = NH_ORIGIN,
                labelPrefix = "$name - NHPlayer",
                forceM3u8 = forceM3u8,
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            )
        }

        // 3) Fallback: decode Base64 `vid` parameter (`url|timestamp|hash`) if HTML yielded no stream
        var foundFromVid = false
        if (!foundFromHtml) {
            val vidParam = extractQueryParam(playerUrl, "vid")
            val decodedVid = decodeBase64Safe(vidParam)
                ?: vidParam?.takeIf { it.startsWith("http", ignoreCase = true) }
            val rawVideoUrl = decodedVid?.substringBefore("|")?.trim()
            val videoUrl = rawVideoUrl?.let { resolveUrl(NH_REFERER, it) }
            if (videoUrl != null && !isBlockedHost(videoUrl)) {
                foundFromVid = emitDirectLink(
                    linkUrl = videoUrl,
                    label = "$name - NHPlayer",
                    referer = NH_REFERER,
                    origin = NH_ORIGIN,
                    forceM3u8 = forceM3u8,
                    seenLinks = seenLinks,
                    callback = callback
                )
            }
        }

        return foundFromHtml || foundFromVid
    }

    private suspend fun extractMediaFromPage(
        baseUrl: String,
        doc: Document,
        normalizedHtml: String,
        referer: String,
        origin: String,
        labelPrefix: String,
        forceM3u8: Boolean = false,
        seenLinks: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false

        // Subtitles from <track> tags
        for (track in doc.select("track[src], track[data-src]")) {
            val rawSub = track.attr("src").ifBlank { track.attr("data-src") }
            val subUrl = resolveUrl(baseUrl, rawSub) ?: continue
            if (isBlockedHost(subUrl) || !seenSubs.add(subUrl)) continue
            val trackLang = track.attr("label").ifBlank { track.attr("srclang") }
                .ifBlank { inferSubtitleLang(subUrl) }
            subtitleCallback.invoke(newSubtitleFile(trackLang, subUrl))
        }

        // Direct <video> / <source> tags (also supports extension-less video URLs when inside <source>)
        for (el in doc.select("video source, video[src], video[data-src], source[src], source[data-src]")) {
            val rawSrc = el.attr("src").ifBlank { el.attr("data-src") }
            val srcUrl = resolveUrl(baseUrl, rawSrc) ?: continue
            if (isBlockedHost(srcUrl)) continue
            val typeAttr = el.attr("type").lowercase()
            val qualityLabel = el.attr("label").ifBlank { el.attr("size") }.ifBlank { el.attr("res") }
            val displayLabel = if (qualityLabel.isNotBlank()) "$labelPrefix - $qualityLabel" else labelPrefix
            val isM3u8 = forceM3u8 || typeAttr.contains("mpegurl") || typeAttr.contains("m3u8")
            if (emitDirectLink(srcUrl, displayLabel, referer, origin, isM3u8, seenLinks, callback, qualityLabel)) {
                found = true
            }
        }

        // data-file / data-video / data-url attributes with media extension
        for (el in doc.select("[data-file], [data-video], [data-url]")) {
            for (raw in listOf(el.attr("data-file"), el.attr("data-video"), el.attr("data-url"))) {
                if (!raw.contains(".m3u8", ignoreCase = true) && !raw.contains(".mp4", ignoreCase = true)) continue
                val srcUrl = resolveUrl(baseUrl, raw.substringBefore("|")) ?: continue
                if (isBlockedHost(srcUrl)) continue
                val qualityLabel = el.attr("label").ifBlank { el.attr("data-quality") }
                val displayLabel = if (qualityLabel.isNotBlank()) "$labelPrefix - $qualityLabel" else labelPrefix
                if (emitDirectLink(srcUrl, displayLabel, referer, origin, forceM3u8, seenLinks, callback, qualityLabel)) {
                    found = true
                }
            }
        }

        // Inline HTML / JS media URLs
        if (extractMediaFromText(baseUrl, normalizedHtml, referer, origin, labelPrefix, forceM3u8, seenLinks, callback)) {
            found = true
        }

        // Base64 atob("...") strings
        for (atobMatch in ATOB_REGEX.findAll(normalizedHtml)) {
            val decoded = decodeBase64Safe(atobMatch.groupValues[1]) ?: continue
            val normDecoded = normalizeEscapedText(decoded)
            if (extractMediaFromText(baseUrl, normDecoded, referer, origin, labelPrefix, forceM3u8, seenLinks, callback)) {
                found = true
            }
        }

        // Packed JS scripts
        for (script in doc.select("script")) {
            val scriptText = script.data()
            if (scriptText.contains("eval(function(p,a,c,k,e", ignoreCase = true)) {
                val unpacked = runCatching { getAndUnpack(scriptText) }.getOrNull()
                    ?.let { normalizeEscapedText(it) } ?: continue
                if (extractMediaFromText(baseUrl, unpacked, referer, origin, labelPrefix, forceM3u8, seenLinks, callback)) {
                    found = true
                }
            }
        }

        return found
    }

    private suspend fun extractMediaFromText(
        baseUrl: String,
        text: String,
        referer: String,
        origin: String,
        labelPrefix: String,
        forceM3u8: Boolean,
        seenLinks: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        for (match in MEDIA_REGEX.findAll(text)) {
            val linkUrl = resolveUrl(baseUrl, match.value) ?: continue
            if (isBlockedHost(linkUrl)) continue
            if (emitDirectLink(linkUrl, labelPrefix, referer, origin, forceM3u8, seenLinks, callback)) {
                found = true
            }
        }
        for (match in RELATIVE_MEDIA_REGEX.findAll(text)) {
            val captured = match.groupValues.getOrNull(1).orEmpty()
            val linkUrl = resolveUrl(baseUrl, captured) ?: continue
            if (isBlockedHost(linkUrl)) continue
            if (emitDirectLink(linkUrl, labelPrefix, referer, origin, forceM3u8, seenLinks, callback)) {
                found = true
            }
        }
        return found
    }

    private suspend fun emitDirectLink(
        linkUrl: String,
        label: String,
        referer: String,
        origin: String,
        forceM3u8: Boolean,
        seenLinks: MutableSet<String>,
        callback: (ExtractorLink) -> Unit,
        qualityHint: String = ""
    ): Boolean {
        val cleaned = linkUrl.substringBefore("|").trim()
        if (!cleaned.startsWith("http", ignoreCase = true)) return false
        if (!seenLinks.add(cleaned)) return false

        val isM3u8 = forceM3u8 ||
            cleaned.substringBefore("?").endsWith(".m3u8", ignoreCase = true) ||
            cleaned.contains(".m3u8", ignoreCase = true)

        val headers = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to referer,
            "Origin" to origin
        )

        callback.invoke(
            newExtractorLink(
                source = name,
                name = label,
                url = cleaned,
                type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = referer
                this.quality = parseQuality(qualityHint.ifBlank { cleaned })
                this.headers = headers
            }
        )
        return true
    }

    private fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter("?", "").substringBefore("#")
        if (query.isBlank()) return null
        for (pair in query.split("&")) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            if (pair.substring(0, idx).equals(key, ignoreCase = true)) {
                return pair.substring(idx + 1)
            }
        }
        return null
    }

    private fun decodeBase64Safe(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val urlDecoded = URLDecoder.decode(raw.trim(), "UTF-8")
            val normalized = urlDecoded
                .replace(' ', '+')
                .replace('-', '+')
                .replace('_', '/')
                .replace("\n", "")
                .replace("\r", "")
            val padLen = (4 - normalized.length % 4) % 4
            val padded = normalized + "=".repeat(padLen)
            String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8).trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun normalizeEscapedText(raw: String): String {
        return raw
            .replace("\\/", "/")
            .replace("\\u002F", "/", ignoreCase = true)
            .replace("\\u003A", ":", ignoreCase = true)
            .replace("\\u003F", "?", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\u003D", "=", ignoreCase = true)
            .replace("&amp;", "&")
    }

    private fun resolveUrl(baseUrl: String, rawUrl: String): String? {
        val cleaned = rawUrl.trim().replace("&amp;", "&")
        if (cleaned.isBlank() ||
            cleaned.startsWith("data:", ignoreCase = true) ||
            cleaned.startsWith("javascript:", ignoreCase = true) ||
            cleaned.equals("about:blank", ignoreCase = true)
        ) {
            return null
        }
        return when {
            cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            else -> runCatching { URI(baseUrl).resolve(cleaned).toString() }
                .getOrElse {
                    runCatching {
                        val base = URI(baseUrl)
                        val origin = "${base.scheme}://${base.authority}"
                        "$origin/${cleaned.trimStart('/')}"
                    }.getOrNull()
                }
        }
    }

    private fun inferSubtitleLang(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("/hindi/") || lower.contains("_hi.") -> "Hindi"
            lower.contains("/english/") || lower.contains("_en.") -> "English"
            lower.contains("/spanish/") || lower.contains("_es.") -> "Spanish"
            lower.contains("/indonesian/") || lower.contains("_id.") -> "Indonesian"
            lower.contains("/french/") || lower.contains("_fr.") -> "French"
            lower.contains("/arabic/") || lower.contains("_ar.") -> "Arabic"
            lower.contains("/portuguese/") || lower.contains("_pt.") -> "Portuguese"
            lower.contains("/german/") || lower.contains("_de.") -> "German"
            else -> "English"
        }
    }

    private fun isBlockedHost(url: String): Boolean {
        val lower = url.lowercase()
        return listOf(
            "recaptcha", "google.com", "gstatic.com", "googletagmanager",
            "disqus.com", "disquscdn.com", "hentaigold", "waust.at",
            "cloudflareinsights", "doubleclick", "theporndude"
        ).any { lower.contains(it) }
    }

    private fun parseQuality(label: String): Int {
        return when {
            label.contains("2160") || label.contains("4k", ignoreCase = true) -> Qualities.P2160.value
            label.contains("1440") -> Qualities.P1440.value
            label.contains("1080") -> Qualities.P1080.value
            label.contains("720") -> Qualities.P720.value
            label.contains("480") -> Qualities.P480.value
            label.contains("360") -> Qualities.P360.value
            else -> Qualities.Unknown.value
        }
    }
}

