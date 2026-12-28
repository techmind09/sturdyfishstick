package com.sturdyfishstick

import android.util.Base64
import android.util.Log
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
        private const val TAG = "HentaiFox"
        private const val NH_ORIGIN = "https://nhplayer.com"
        private const val NH_REFERER = "https://nhplayer.com/"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"

        private val MEDIA_REGEX = Regex(
            """(?:https?:)?//[^"'\s<>\\|)`\],;]+\.(?:m3u8|mp4)(?:\?[^"'\s<>\\|)`\],;]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val RELATIVE_MEDIA_REGEX = Regex(
            """(?:file|src|source|url|video_url)\s*["']?\s*[:=]\s*["']([^"'|]+\.(?:m3u8|mp4)(?:\?[^"'|]*)?)["']""",
            RegexOption.IGNORE_CASE
        )
        private val PHP_STREAM_REGEX = Regex(
            """(?:(?:https?:)?//(?:[a-z0-9-]+\.)?nhplayer\.com)?(?:\.\./|/|\b)(?:stream|video|play|proxy|source|hls|mp4|file|cdn)\.php\?[^"'\s<>\\)`\],;]+""",
            RegexOption.IGNORE_CASE
        )
        private val JS_PLAYER_KEY_REGEX = Regex(
            """\b(?:file|video_url|stream_url|hls_url|mp4_url|hls|mp4)\s*["']?\s*[:=]\s*["']((?:https?:)?//[^"'|\s<>\\]+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_ANY_REGEX = Regex(
            """(?:https?:)?//(?:[a-z0-9-]+\.)?nhplayer\.com/[^"'\s<>\\)`\],;]+""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_PHP_REGEX = Regex(
            """(?:https?:)?//(?:[a-z0-9-]+\.)?nhplayer\.com/player\.php\?[^"'\s<>\\)`\],;]+""",
            RegexOption.IGNORE_CASE
        )
        private val NH_PLAYER_REL_PHP_REGEX = Regex(
            """(?:\.\./|/|\b)player\.php\?[^"'\s<>\\)`\],;]+""",
            RegexOption.IGNORE_CASE
        )
        private val ATOB_REGEX = Regex(
            """atob\s*\(\s*["']([A-Za-z0-9+/=_\-]+)["']\s*\)""",
            RegexOption.IGNORE_CASE
        )
        private val BASE64_HTTP_REGEX = Regex(
            """aHR0c[A-Za-z0-9+/=_\-]{16,}"""
        )
        private val BG_URL_REGEX = Regex(
            """background(?:-image)?\s*:\s*url\(\s*["']?([^"')]+)["']?\s*\)""",
            RegexOption.IGNORE_CASE
        )
        private val META_REFRESH_REGEX = Regex(
            """url\s*=\s*['"]?([^'";\s]+)""",
            RegexOption.IGNORE_CASE
        )
    }

    private data class MediaCandidate(
        val url: String,
        val label: String,
        val qualityHint: String = "",
        val forceM3u8: Boolean = false,
        val priority: Int = 50
    )

    private sealed class ProbeResult {
        data class Ok(
            val finalUrl: String,
            val referer: String,
            val headers: Map<String, String>,
            val isM3u8: Boolean
        ) : ProbeResult()

        object RejectNonMedia : ProbeResult()
        object Failed : ProbeResult()
    }

    private val requestHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/",
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Upgrade-Insecure-Requests" to "1"
        )

    private fun posterHeadersFor(url: String): Map<String, String> {
        val referer = if (url.contains("nhplayer.com", ignoreCase = true)) {
            NH_REFERER
        } else {
            "$mainUrl/"
        }
        return mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to referer,
            "Accept" to "image/avif,image/webp,image/apng,image/png,image/*,*/*;q=0.8"
        )
    }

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
        val posterUrl = selectFirst("div.video_cover img, img")
            ?.extractImageUrl(href)
            ?: coverUrlFromSlug(href)

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = posterUrl?.let { posterHeadersFor(it) }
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

                val poster = el.selectFirst("img")?.extractImageUrl(href)

                newTvSeriesSearchResponse(title, href, TvType.NSFW) {
                    this.posterUrl = poster
                    this.posterHeaders = poster?.let { posterHeadersFor(it) }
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

    private fun Element.isInSubOverview(): Boolean {
        return parents().any { it.hasClass("sub_overview") }
    }

    private fun Element.extractImageUrl(baseUrl: String = "$mainUrl/"): String? {
        return listOf(
            attr("data-src"),
            attr("data-original"),
            attr("data-lazy-src"),
            attr("data-cfsrc"),
            attr("src")
        ).firstOrNull { value ->
            val trimmed = value.trim()
            trimmed.isNotBlank() &&
                !trimmed.startsWith("data:", ignoreCase = true) &&
                !trimmed.contains("load_error.png", ignoreCase = true)
        }?.let { resolveUrl(baseUrl, it) }
    }

    private fun coverUrlFromSlug(url: String): String? {
        val slug = extractVideoSlug(url) ?: return null
        return "$mainUrl/thumbs/covers/$slug.png"
    }

    private fun extractVideoSlug(url: String): String? {
        val path = url.substringBefore("?").substringBefore("#").trimEnd('/')
        val idx = path.indexOf("/video/", ignoreCase = true)
        if (idx < 0) return null
        return path.substring(idx + "/video/".length)
            .substringBefore("/")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun extractPagePoster(doc: Document, pageUrl: String, normalizedHtml: String): String? {
        val slug = extractVideoSlug(pageUrl)

        val metaPoster = listOf(
            doc.selectFirst("meta[property=og:image]")?.attr("content"),
            doc.selectFirst("meta[name=twitter:image]")?.attr("content"),
            doc.selectFirst("meta[name=twitter:image:src]")?.attr("content"),
            doc.selectFirst("link[rel=image_src]")?.attr("href"),
            doc.selectFirst("video")?.attr("poster")
        ).firstNotNullOfOrNull { raw ->
            raw?.takeIf { it.isNotBlank() && !it.contains("load_error.png", ignoreCase = true) }
                ?.let { resolveUrl(pageUrl, it) }
        }
        if (metaPoster != null) return metaPoster

        if (slug != null) {
            val matchingImg = doc.select("img").firstNotNullOfOrNull { img ->
                img.extractImageUrl(pageUrl)?.takeIf {
                    it.contains("/thumbs/covers/$slug", ignoreCase = true)
                }
            }
            if (matchingImg != null) return matchingImg
        }

        val mainImg = doc.select(
            "div.video_cover img, img[data-src*=thumbs/covers], img[src*=thumbs/covers], img[data-src*=thumbs/], img[src*=thumbs/], div.cover img, div.poster img, .video_thumb img, img.cover, img.poster"
        )
            .filterNot { it.isNavOrFooter() || it.isInSubOverview() }
            .firstNotNullOfOrNull { it.extractImageUrl(pageUrl) }
        if (mainImg != null) return mainImg

        val bgPoster = doc.select("[style*=background]")
            .filterNot { it.isNavOrFooter() || it.isInSubOverview() }
            .firstNotNullOfOrNull { el ->
                val raw = BG_URL_REGEX.find(el.attr("style"))?.groupValues?.getOrNull(1)
                raw?.let { resolveUrl(pageUrl, it) }
                    ?.takeIf {
                        !it.contains("logo", ignoreCase = true) &&
                            !it.contains("load_error.png", ignoreCase = true)
                    }
            }
        if (bgPoster != null) return bgPoster

        coverUrlFromSlug(pageUrl)?.let { return it }

        for (match in NH_PLAYER_PHP_REGEX.findAll(normalizedHtml)) {
            val decodedPreview = decodeBase64Safe(extractQueryParam(match.value, "i"))
            val previewUrl = decodedPreview?.let { resolveUrl(NH_REFERER, it) }
            if (previewUrl != null) return previewUrl
        }

        return null
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$mainUrl/search/?q=$encoded"
        val doc = app.get(url, headers = requestHeaders).document
        return doc.select("div.sub_overview a.a_item").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val fixedUrl = fixUrl(url)
        val response = runCatching {
            app.get(fixedUrl, headers = requestHeaders, allowRedirects = true)
        }.onFailure {
            Log.e(TAG, "load() GET failed for $fixedUrl: ${it.message}", it)
        }.getOrNull() ?: return null

        val pageUrl = response.url.ifBlank { fixedUrl }
        val rawHtml = response.text
        val doc = runCatching { response.document }.getOrElse { Jsoup.parse(rawHtml, pageUrl) }
        val normalizedHtml = normalizeEscapedText(rawHtml)

        Log.d(
            TAG,
            "load() code=${response.code} url=$pageUrl len=${rawHtml.length} cf=${rawHtml.contains("Just a moment", ignoreCase = true)}"
        )

        if (response.code !in 200..299) {
            Log.e(TAG, "load() bad HTTP status ${response.code} for $pageUrl")
            return null
        }

        if (pageUrl.contains("/series/", ignoreCase = true)) {
            return loadCollection(pageUrl, doc)
        }

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore(" | HentaiFox")
            ?.substringBefore(" - HentaiFox")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.title()
                .substringBefore(" | HentaiFox")
                .substringBefore(" - HentaiFox")
                .trim()
                .takeIf { it.isNotBlank() }
            ?: extractVideoSlug(pageUrl)?.replace('-', ' ')
                ?.replaceFirstChar { it.uppercase() }
            ?: run {
                Log.e(TAG, "load() title missing for $pageUrl")
                return null
            }

        val poster = extractPagePoster(doc, pageUrl, normalizedHtml)
        Log.d(TAG, "load() title=$title poster=$poster")

        val description = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val recommendations = doc.select("div.sub_overview a.a_item")
            .mapNotNull { it.toSearchResult() }
            .filter { it.url != pageUrl }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, pageUrl, TvType.NSFW, pageUrl) {
            this.posterUrl = poster
            this.backgroundPosterUrl = poster
            this.posterHeaders = poster?.let { posterHeadersFor(it) }
            this.plot = description
            if (recommendations.isNotEmpty()) this.recommendations = recommendations
        }
    }

    private suspend fun loadCollection(fixedUrl: String, doc: Document): LoadResponse? {
        val primary = doc.select("div.sub_overview a.a_item")
            .filter { it.attr("href").contains("/video/", ignoreCase = true) }

        val videoElements = (if (primary.isNotEmpty()) {
            primary
        } else {
            doc.select("a[href*=/video/]").filterNot { it.isNavOrFooter() }
        }).distinctBy { fixUrl(it.attr("href").trim()) }

        Log.d(TAG, "loadCollection() url=$fixedUrl primary=${primary.size} total=${videoElements.size}")

        val episodes = videoElements.mapIndexedNotNull { index, el ->
            val rawHref = el.attr("href").trim()
            if (rawHref.isBlank()) return@mapIndexedNotNull null

            val epUrl = fixUrl(rawHref)
            val epTitle = el.selectFirst("div.video_title, h2, h3, span")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: el.text().trim().takeIf { it.isNotBlank() }
                ?: el.attr("title").trim().takeIf { it.isNotBlank() }
                ?: "Episode ${index + 1}"
            val epPoster = el.selectFirst("div.video_cover img, img")
                ?.extractImageUrl(epUrl)
                ?: coverUrlFromSlug(epUrl)

            newEpisode(epUrl) {
                this.name = epTitle
                this.posterUrl = epPoster
                this.episode = index + 1
            }
        }

        if (episodes.isEmpty()) {
            Log.e(TAG, "loadCollection() 0 episodes found on $fixedUrl")
            return null
        }

        val rawTitle = doc.selectFirst("h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.substringBefore(" | HentaiFox")
                ?.substringBefore(" - HentaiFox")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: doc.title()
                .substringBefore(" | HentaiFox")
                .substringBefore(" - HentaiFox")
                .trim()
                .takeIf { it.isNotBlank() }
            ?: fixedUrl.trimEnd('/').substringAfterLast('/')
                .replace('-', ' ')
                .replaceFirstChar { it.uppercase() }

        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { resolveUrl(fixedUrl, it) }
            ?: episodes.firstOrNull()?.posterUrl

        return newTvSeriesLoadResponse(rawTitle, fixedUrl, TvType.NSFW, episodes) {
            this.posterUrl = poster
            this.backgroundPosterUrl = poster
            this.posterHeaders = poster?.let { posterHeadersFor(it) }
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

        val response = runCatching {
            app.get(fixedUrl, headers = requestHeaders, allowRedirects = true)
        }.onFailure {
            Log.e(TAG, "loadLinks() GET failed for $fixedUrl: ${it.message}", it)
        }.getOrNull() ?: return false

        val pageUrl = response.url.ifBlank { fixedUrl }
        val rawHtml = response.text
        Log.d(TAG, "loadLinks() code=${response.code} url=$pageUrl len=${rawHtml.length}")
        if (response.code !in 200..299) return false

        val doc = runCatching { response.document }.getOrElse { Jsoup.parse(rawHtml, pageUrl) }
        val normalizedHtml = normalizeEscapedText(rawHtml)

        return scanHostPage(
            pageUrl = pageUrl,
            doc = doc,
            normalizedHtml = normalizedHtml,
            allowSameOriginHop = true,
            seenPages = seenPages,
            seenLinks = seenLinks,
            seenSubs = seenSubs,
            subtitleCallback = subtitleCallback,
            callback = callback
        )
    }

    private suspend fun scanHostPage(
        pageUrl: String,
        doc: Document,
        normalizedHtml: String,
        allowSameOriginHop: Boolean,
        seenPages: MutableSet<String>,
        seenLinks: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false

        // 1) Direct nhplayer.com/player.php?... URLs
        for (match in NH_PLAYER_PHP_REGEX.findAll(normalizedHtml)) {
            val phpUrl = resolveUrl(pageUrl, match.value) ?: continue
            if (seenPages.add(phpUrl)) {
                if (resolveNHPlayerPhp(phpUrl, NH_REFERER, seenLinks, seenSubs, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        // 2) nhplayer.com embed pages (/v/..., /e/..., etc.)
        val nhCandidates = mutableListOf<String>()
        for (el in doc.select(
            "iframe[src], iframe[data-src], iframe[data-litespeed-src], iframe[data-lazy-src], [data-embed], [data-player], [data-iframe], [data-video], [data-url], [data-src], a[href*=nhplayer.com]"
        )) {
            listOf(
                el.attr("src"),
                el.attr("data-src"),
                el.attr("data-litespeed-src"),
                el.attr("data-lazy-src"),
                el.attr("data-embed"),
                el.attr("data-player"),
                el.attr("data-iframe"),
                el.attr("data-video"),
                el.attr("data-url"),
                el.attr("href")
            ).forEach { raw ->
                if (raw.contains("nhplayer.com", ignoreCase = true)) {
                    resolveUrl(pageUrl, raw)?.takeIf { !isStaticAssetUrl(it) }?.let { nhCandidates.add(it) }
                }
            }
        }
        for (match in NH_PLAYER_ANY_REGEX.findAll(normalizedHtml)) {
            resolveUrl(pageUrl, match.value)?.takeIf { !isStaticAssetUrl(it) }?.let { nhCandidates.add(it) }
        }
        doc.select("meta[http-equiv=refresh]").forEach { meta ->
            val refreshUrl = META_REFRESH_REGEX.find(meta.attr("content"))?.groupValues?.getOrNull(1)
            val resolved = refreshUrl?.let { resolveUrl(pageUrl, it) }
            if (resolved != null && resolved.contains("nhplayer.com", ignoreCase = true) && !isStaticAssetUrl(resolved)) {
                nhCandidates.add(resolved)
            }
        }
        for (script in doc.select("script")) {
            val data = script.data()
            if (data.contains("eval(function(p,a,c,k,e", ignoreCase = true)) {
                val unpacked = runCatching { getAndUnpack(data) }.getOrNull()?.let { normalizeEscapedText(it) }
                    ?: continue
                for (match in NH_PLAYER_ANY_REGEX.findAll(unpacked)) {
                    resolveUrl(pageUrl, match.value)?.takeIf { !isStaticAssetUrl(it) }?.let { nhCandidates.add(it) }
                }
            }
        }

        if (nhCandidates.isNotEmpty()) {
            Log.d(TAG, "scanHostPage() nhCandidates=${nhCandidates.distinct()}")
        }

        for (nhUrl in nhCandidates.distinct()) {
            if (!seenPages.add(nhUrl)) continue
            val ok = if (nhUrl.contains("/player.php", ignoreCase = true)) {
                resolveNHPlayerPhp(nhUrl, NH_REFERER, seenLinks, seenSubs, subtitleCallback, callback)
            } else {
                resolveNHPlayerEmbed(nhUrl, pageUrl, seenPages, seenLinks, seenSubs, subtitleCallback, callback)
            }
            if (ok) found = true
        }

        if (found) return true

        // 3) Base64 / atob() candidates on HentaiFox page
        val hostBase64Candidates = mutableListOf<MediaCandidate>()
        if (collectBase64Candidates(
                text = normalizedHtml,
                baseUrl = pageUrl,
                pageReferer = pageUrl,
                labelPrefix = name,
                allowNhRecursion = true,
                outCandidates = hostBase64Candidates,
                seenPages = seenPages,
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            ) == true
        ) {
            return true
        }

        // 4) Other iframes (+ 1-hop same-origin wrapper)
        val mainHost = runCatching { URI(mainUrl).host.lowercase() }.getOrNull().orEmpty()
        var sameOriginCount = 0
        for (iframe in doc.select("iframe[src], iframe[data-src], iframe[data-litespeed-src], iframe[data-lazy-src]")) {
            val rawIframe = iframe.attr("src")
                .ifBlank { iframe.attr("data-src") }
                .ifBlank { iframe.attr("data-litespeed-src") }
                .ifBlank { iframe.attr("data-lazy-src") }
            val fixedIframe = resolveUrl(pageUrl, rawIframe) ?: continue
            if (isBlockedHost(fixedIframe) || fixedIframe.contains("nhplayer.com", ignoreCase = true)) continue
            if (!seenPages.add(fixedIframe)) continue

            val iframeHost = runCatching { URI(fixedIframe).host.lowercase() }.getOrNull().orEmpty()
            if (allowSameOriginHop && mainHost.isNotBlank() && iframeHost == mainHost && sameOriginCount < 3) {
                sameOriginCount++
                val wrapResp = runCatching {
                    app.get(
                        fixedIframe,
                        headers = mapOf(
                            "User-Agent" to USER_AGENT,
                            "Referer" to pageUrl,
                            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                        ),
                        allowRedirects = true
                    )
                }.getOrNull()
                if (wrapResp != null && wrapResp.code in 200..299) {
                    val wrapUrl = wrapResp.url.ifBlank { fixedIframe }
                    val wrapDoc = runCatching { wrapResp.document }.getOrElse { Jsoup.parse(wrapResp.text, wrapUrl) }
                    val wrapHtml = normalizeEscapedText(wrapResp.text)
                    if (scanHostPage(
                            pageUrl = wrapUrl,
                            doc = wrapDoc,
                            normalizedHtml = wrapHtml,
                            allowSameOriginHop = false,
                            seenPages = seenPages,
                            seenLinks = seenLinks,
                            seenSubs = seenSubs,
                            subtitleCallback = subtitleCallback,
                            callback = callback
                        )
                    ) {
                        return true
                    }
                    continue
                }
            }

            if (loadExtractor(fixedIframe, pageUrl, subtitleCallback, callback)) {
                return true
            }
        }

        // 5) Direct media candidates on host page itself
        val hostCandidates = mutableListOf<MediaCandidate>()
        collectPageMediaCandidates(
            baseUrl = pageUrl,
            doc = doc,
            normalizedHtml = normalizedHtml,
            labelPrefix = name,
            forceM3u8 = false,
            includePhpStreams = false,
            outCandidates = hostCandidates,
            seenSubs = seenSubs,
            subtitleCallback = subtitleCallback
        )
        hostCandidates.addAll(hostBase64Candidates)

        return emitBestCandidates(
            candidates = hostCandidates,
            primaryReferer = pageUrl,
            secondaryReferer = "$mainUrl/",
            origin = mainUrl,
            seenLinks = seenLinks,
            callback = callback
        )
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
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Upgrade-Insecure-Requests" to "1"
        )

        val response = runCatching {
            app.get(embedUrl, headers = embedHeaders, allowRedirects = true)
        }.onFailure {
            Log.e(TAG, "nhEmbed GET failed for $embedUrl: ${it.message}", it)
        }.getOrNull() ?: return false

        val finalUrl = response.url.ifBlank { embedUrl }
        Log.d(TAG, "nhEmbed code=${response.code} url=$finalUrl len=${response.text.length}")

        if (finalUrl.contains("/player.php", ignoreCase = true) && seenPages.add(finalUrl)) {
            if (resolveNHPlayerPhp(finalUrl, embedUrl, seenLinks, seenSubs, subtitleCallback, callback)) {
                return true
            }
        }
        if (response.code !in 200..299) return false

        val doc = runCatching { response.document }.getOrElse { Jsoup.parse(response.text, finalUrl) }
        val normalizedHtml = normalizeEscapedText(response.text)

        val playerPhpUrls = mutableListOf<String>()

        for (el in doc.select("iframe[src], iframe[data-src], iframe[data-lazy-src]")) {
            val raw = el.attr("src").ifBlank { el.attr("data-src") }.ifBlank { el.attr("data-lazy-src") }
            val resolved = resolveUrl(finalUrl, raw) ?: continue
            if (resolved.contains("player.php", ignoreCase = true)) {
                playerPhpUrls.add(resolved)
            } else if (!isBlockedHost(resolved) && !resolved.contains("nhplayer.com", ignoreCase = true)) {
                if (seenPages.add(resolved) && loadExtractor(resolved, finalUrl, subtitleCallback, callback)) {
                    found = true
                }
            }
        }
        doc.select("meta[http-equiv=refresh]").forEach { meta ->
            val refreshUrl = META_REFRESH_REGEX.find(meta.attr("content"))?.groupValues?.getOrNull(1)
            val resolved = refreshUrl?.let { resolveUrl(finalUrl, it) }
            if (resolved != null && resolved.contains("player.php", ignoreCase = true)) {
                playerPhpUrls.add(resolved)
            }
        }
        for (form in doc.select("form[action*=player.php]")) {
            val action = resolveUrl(finalUrl, form.attr("action")) ?: continue
            val params = form.select("input[name]").mapNotNull { input ->
                val k = input.attr("name").trim()
                if (k.isBlank()) return@mapNotNull null
                "$k=${URLEncoder.encode(input.attr("value"), "UTF-8")}"
            }
            val fullUrl = if (params.isNotEmpty()) {
                val sep = if (action.contains("?")) "&" else "?"
                "$action$sep${params.joinToString("&")}"
            } else {
                action
            }
            playerPhpUrls.add(fullUrl)
        }
        for (match in NH_PLAYER_PHP_REGEX.findAll(normalizedHtml)) {
            resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
        }
        for (match in NH_PLAYER_REL_PHP_REGEX.findAll(normalizedHtml)) {
            resolveUrl(finalUrl, match.value)?.let { playerPhpUrls.add(it) }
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
        if (found) return true

        val candidates = mutableListOf<MediaCandidate>()
        collectPageMediaCandidates(
            baseUrl = finalUrl,
            doc = doc,
            normalizedHtml = normalizedHtml,
            labelPrefix = "$name - NHPlayer",
            forceM3u8 = false,
            includePhpStreams = true,
            outCandidates = candidates,
            seenSubs = seenSubs,
            subtitleCallback = subtitleCallback
        )
        if (collectBase64Candidates(
                text = normalizedHtml,
                baseUrl = finalUrl,
                pageReferer = finalUrl,
                labelPrefix = "$name - NHPlayer",
                allowNhRecursion = true,
                outCandidates = candidates,
                seenPages = seenPages,
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            ) == true
        ) {
            return true
        }

        return emitBestCandidates(
            candidates = candidates,
            primaryReferer = NH_REFERER,
            secondaryReferer = finalUrl,
            origin = NH_ORIGIN,
            seenLinks = seenLinks,
            callback = callback
        )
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
        val decodedSub = decodeBase64Safe(extractQueryParam(playerUrl, "s"))
        if (!decodedSub.isNullOrBlank()) {
            val subUrl = resolveUrl(NH_REFERER, decodedSub.replace(" ", "%20"))
            if (subUrl != null && !isBlockedHost(subUrl) && seenSubs.add(subUrl)) {
                subtitleCallback.invoke(newSubtitleFile(inferSubtitleLang(subUrl), subUrl))
            }
        }

        val candidates = mutableListOf<MediaCandidate>()
        val playerHeaders = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to nhReferer.ifBlank { NH_REFERER },
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
            "Upgrade-Insecure-Requests" to "1"
        )

        // 2) Fetch player.php HTML and gather prioritized media candidates
        var effectivePlayerUrl = playerUrl
        val response = runCatching {
            app.get(playerUrl, headers = playerHeaders, allowRedirects = true)
        }.onFailure {
            Log.e(TAG, "player.php GET failed for $playerUrl: ${it.message}", it)
        }.getOrNull()

        Log.d(
            TAG,
            "player.php code=${response?.code} url=${response?.url} len=${response?.text?.length}"
        )

        if (response != null && response.code in 200..299) {
            effectivePlayerUrl = response.url.ifBlank { playerUrl }
            val normalizedHtml = normalizeEscapedText(response.text)
            val doc = runCatching { response.document }.getOrElse { Jsoup.parse(response.text, effectivePlayerUrl) }

            collectPageMediaCandidates(
                baseUrl = effectivePlayerUrl,
                doc = doc,
                normalizedHtml = normalizedHtml,
                labelPrefix = "$name - NHPlayer",
                forceM3u8 = forceM3u8,
                includePhpStreams = true,
                outCandidates = candidates,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback
            )
            collectBase64Candidates(
                text = normalizedHtml,
                baseUrl = effectivePlayerUrl,
                pageReferer = effectivePlayerUrl,
                labelPrefix = "$name - NHPlayer",
                allowNhRecursion = false,
                outCandidates = candidates,
                seenPages = mutableSetOf(),
                seenLinks = seenLinks,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback
            )
        }

        // 3) Lower-priority fallback: decoded `vid` parameter (`url|timestamp|hash`)
        val vidParam = extractQueryParam(playerUrl, "vid")
        val decodedVid = decodeBase64Safe(vidParam)
            ?: vidParam?.takeIf { it.startsWith("http", ignoreCase = true) }
        val rawVidUrl = decodedVid?.substringBefore("|")?.trim()
        val vidUrl = rawVidUrl?.let { resolveUrl(NH_REFERER, it) }
        if (vidUrl != null && !isBlockedHost(vidUrl) && !isStaticAssetUrl(vidUrl)) {
            candidates.add(
                MediaCandidate(
                    url = vidUrl,
                    label = "$name - NHPlayer",
                    forceM3u8 = forceM3u8,
                    priority = 80
                )
            )
        }

        return emitBestCandidates(
            candidates = candidates,
            primaryReferer = NH_REFERER,
            secondaryReferer = effectivePlayerUrl,
            origin = NH_ORIGIN,
            seenLinks = seenLinks,
            callback = callback
        )
    }

    private suspend fun collectPageMediaCandidates(
        baseUrl: String,
        doc: Document,
        normalizedHtml: String,
        labelPrefix: String,
        forceM3u8: Boolean,
        includePhpStreams: Boolean,
        outCandidates: MutableList<MediaCandidate>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        // Subtitles from <track> tags
        for (track in doc.select("track[src], track[data-src]")) {
            val rawSub = track.attr("src").ifBlank { track.attr("data-src") }
            val subUrl = resolveUrl(baseUrl, rawSub) ?: continue
            if (isBlockedHost(subUrl) || !seenSubs.add(subUrl)) continue
            val trackLang = track.attr("label").ifBlank { track.attr("srclang") }
                .ifBlank { inferSubtitleLang(subUrl) }
            subtitleCallback.invoke(newSubtitleFile(trackLang, subUrl))
        }

        // Priority 10: <video> / <source> tags
        for (el in doc.select("video source, video[src], video[data-src], source[src], source[data-src]")) {
            val rawSrc = el.attr("src").ifBlank { el.attr("data-src") }
            val srcUrl = resolveUrl(baseUrl, rawSrc) ?: continue
            if (isBlockedHost(srcUrl) || isStaticAssetUrl(srcUrl)) continue
            val typeAttr = el.attr("type").lowercase()
            val qualityLabel = el.attr("label").ifBlank { el.attr("size") }.ifBlank { el.attr("res") }
            val displayLabel = if (qualityLabel.isNotBlank()) "$labelPrefix - $qualityLabel" else labelPrefix
            val isM3u8 = forceM3u8 || typeAttr.contains("mpegurl") || typeAttr.contains("m3u8")
            outCandidates.add(
                MediaCandidate(
                    url = srcUrl,
                    label = displayLabel,
                    qualityHint = qualityLabel,
                    forceM3u8 = isM3u8,
                    priority = 10
                )
            )
        }

        // Priority 15: data-file / data-video / data-url attributes
        for (el in doc.select("[data-file], [data-video], [data-url]")) {
            for (raw in listOf(el.attr("data-file"), el.attr("data-video"), el.attr("data-url"))) {
                if (!raw.contains(".m3u8", ignoreCase = true) && !raw.contains(".mp4", ignoreCase = true)) continue
                val srcUrl = resolveUrl(baseUrl, raw.substringBefore("|")) ?: continue
                if (isBlockedHost(srcUrl) || isStaticAssetUrl(srcUrl)) continue
                val qualityLabel = el.attr("label").ifBlank { el.attr("data-quality") }
                val displayLabel = if (qualityLabel.isNotBlank()) "$labelPrefix - $qualityLabel" else labelPrefix
                outCandidates.add(
                    MediaCandidate(
                        url = srcUrl,
                        label = displayLabel,
                        qualityHint = qualityLabel,
                        forceM3u8 = forceM3u8,
                        priority = 15
                    )
                )
            }
        }

        // Inline scripts & HTML
        collectMediaCandidatesFromText(
            baseUrl = baseUrl,
            text = normalizedHtml,
            labelPrefix = labelPrefix,
            forceM3u8 = forceM3u8,
            includePhpStreams = includePhpStreams,
            outCandidates = outCandidates
        )

        // Packed JS scripts
        for (script in doc.select("script")) {
            val scriptText = script.data()
            if (scriptText.contains("eval(function(p,a,c,k,e", ignoreCase = true)) {
                val unpacked = runCatching { getAndUnpack(scriptText) }.getOrNull()
                    ?.let { normalizeEscapedText(it) } ?: continue
                collectMediaCandidatesFromText(
                    baseUrl = baseUrl,
                    text = unpacked,
                    labelPrefix = labelPrefix,
                    forceM3u8 = forceM3u8,
                    includePhpStreams = includePhpStreams,
                    outCandidates = outCandidates
                )
            }
        }
    }

    private fun collectMediaCandidatesFromText(
        baseUrl: String,
        text: String,
        labelPrefix: String,
        forceM3u8: Boolean,
        includePhpStreams: Boolean,
        outCandidates: MutableList<MediaCandidate>
    ) {
        if (includePhpStreams) {
            for (match in PHP_STREAM_REGEX.findAll(text)) {
                val streamUrl = resolveUrl(baseUrl, match.value) ?: continue
                if (isBlockedHost(streamUrl) || isStaticAssetUrl(streamUrl)) continue
                outCandidates.add(
                    MediaCandidate(
                        url = streamUrl,
                        label = labelPrefix,
                        forceM3u8 = forceM3u8,
                        priority = 20
                    )
                )
            }
        }
        for (match in MEDIA_REGEX.findAll(text)) {
            val linkUrl = resolveUrl(baseUrl, match.value) ?: continue
            if (isBlockedHost(linkUrl) || isStaticAssetUrl(linkUrl)) continue
            outCandidates.add(
                MediaCandidate(
                    url = linkUrl,
                    label = labelPrefix,
                    forceM3u8 = forceM3u8,
                    priority = if (linkUrl.contains("?")) 25 else 35
                )
            )
        }
        for (match in RELATIVE_MEDIA_REGEX.findAll(text)) {
            val captured = match.groupValues.getOrNull(1).orEmpty()
            val linkUrl = resolveUrl(baseUrl, captured) ?: continue
            if (isBlockedHost(linkUrl) || isStaticAssetUrl(linkUrl)) continue
            outCandidates.add(
                MediaCandidate(
                    url = linkUrl,
                    label = labelPrefix,
                    forceM3u8 = forceM3u8,
                    priority = if (linkUrl.contains("?")) 28 else 38
                )
            )
        }
        for (match in JS_PLAYER_KEY_REGEX.findAll(text)) {
            val captured = match.groupValues.getOrNull(1).orEmpty()
            val linkUrl = resolveUrl(baseUrl, captured) ?: continue
            val lowerPath = linkUrl.substringBefore("?").substringBefore("#").lowercase()
            if (isBlockedHost(linkUrl) || isStaticAssetUrl(linkUrl) ||
                lowerPath.endsWith(".srt") || lowerPath.endsWith(".vtt") ||
                linkUrl.contains("nhplayer.com/content/", ignoreCase = true)
            ) {
                continue
            }
            outCandidates.add(
                MediaCandidate(
                    url = linkUrl,
                    label = labelPrefix,
                    forceM3u8 = forceM3u8,
                    priority = 45
                )
            )
        }
    }

    private suspend fun collectBase64Candidates(
        text: String,
        baseUrl: String,
        pageReferer: String,
        labelPrefix: String,
        allowNhRecursion: Boolean,
        outCandidates: MutableList<MediaCandidate>,
        seenPages: MutableSet<String>,
        seenLinks: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean? {
        var foundNh = false
        val encodedTokens = mutableListOf<String>()
        for (match in ATOB_REGEX.findAll(text)) {
            encodedTokens.add(match.groupValues[1])
        }
        for (match in BASE64_HTTP_REGEX.findAll(text)) {
            encodedTokens.add(match.value)
        }

        for (token in encodedTokens.distinct()) {
            val decoded = decodeBase64Safe(token) ?: continue
            val cleanDecoded = normalizeEscapedText(decoded).substringBefore("|").trim()
            if (!cleanDecoded.startsWith("http://", ignoreCase = true) &&
                !cleanDecoded.startsWith("https://", ignoreCase = true)
            ) {
                continue
            }
            if (isBlockedHost(cleanDecoded)) continue

            val pathLower = cleanDecoded.substringBefore("?").substringBefore("#").lowercase()
            if (pathLower.endsWith(".srt") || pathLower.endsWith(".vtt")) {
                val subUrl = resolveUrl(baseUrl, cleanDecoded.replace(" ", "%20")) ?: continue
                if (seenSubs.add(subUrl)) {
                    subtitleCallback.invoke(newSubtitleFile(inferSubtitleLang(subUrl), subUrl))
                }
                continue
            }

            val candidate = cleanDecoded
                .substringBefore(" ")
                .substringBefore("\n")
                .substringBefore("\"")
                .substringBefore("'")
                .trim()
            if (isStaticAssetUrl(candidate)) continue

            if (allowNhRecursion && candidate.contains("nhplayer.com", ignoreCase = true)) {
                if (seenPages.add(candidate)) {
                    val ok = if (candidate.contains("/player.php", ignoreCase = true)) {
                        resolveNHPlayerPhp(candidate, pageReferer, seenLinks, seenSubs, subtitleCallback, callback)
                    } else {
                        resolveNHPlayerEmbed(candidate, pageReferer, seenPages, seenLinks, seenSubs, subtitleCallback, callback)
                    }
                    if (ok) foundNh = true
                }
            } else if (pathLower.endsWith(".m3u8") || pathLower.endsWith(".mp4") ||
                candidate.contains(".m3u8?", ignoreCase = true) || candidate.contains(".mp4?", ignoreCase = true)
            ) {
                outCandidates.add(
                    MediaCandidate(
                        url = candidate,
                        label = labelPrefix,
                        priority = 60
                    )
                )
            }
        }
        return if (foundNh) true else null
    }

    private suspend fun emitBestCandidates(
        candidates: List<MediaCandidate>,
        primaryReferer: String,
        secondaryReferer: String,
        origin: String,
        seenLinks: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val deduped = candidates
            .mapNotNull { cand ->
                val cleaned = cand.url.substringBefore("|").trim()
                if (!cleaned.startsWith("http", ignoreCase = true) || isBlockedHost(cleaned) || isStaticAssetUrl(cleaned)) {
                    null
                } else {
                    cand.copy(url = cleaned)
                }
            }
            .groupBy { it.url }
            .values
            .mapNotNull { group -> group.minByOrNull { it.priority } }
            .sortedWith(
                compareBy<MediaCandidate>(
                    { it.priority },
                    { if (it.url.contains("?")) 0 else 1 },
                    { if (it.forceM3u8 || it.url.contains(".m3u8", ignoreCase = true)) 0 else 1 }
                )
            )

        Log.d(TAG, "emitBestCandidates() count=${deduped.size}")
        if (deduped.isEmpty()) return false

        val nonRejected = mutableListOf<MediaCandidate>()
        var emittedVerified = 0

        for (cand in deduped.take(4)) {
            if (cand.url in seenLinks) continue
            when (val result = probeCandidate(cand, primaryReferer, secondaryReferer, origin)) {
                is ProbeResult.Ok -> {
                    if (seenLinks.add(result.finalUrl)) {
                        seenLinks.add(cand.url)
                        Log.d(TAG, "emit VERIFIED url=${result.finalUrl} ref=${result.referer}")
                        emitLink(
                            url = result.finalUrl,
                            label = cand.label,
                            referer = result.referer,
                            headers = result.headers,
                            isM3u8 = result.isM3u8,
                            qualityHint = cand.qualityHint,
                            callback = callback
                        )
                        emittedVerified++
                        if (emittedVerified >= 2) return true
                    }
                }
                ProbeResult.RejectNonMedia -> {
                    Log.d(TAG, "reject NON-MEDIA url=${cand.url}")
                }
                ProbeResult.Failed -> {
                    nonRejected.add(cand)
                }
            }
        }

        if (emittedVerified > 0) return true

        // Fallback if HEAD/Range probe was blocked across all profiles
        var emittedFallback = false
        for (cand in nonRejected.take(2)) {
            if (!seenLinks.add(cand.url)) continue
            Log.d(TAG, "emit FALLBACK url=${cand.url}")
            val isM3u8 = cand.forceM3u8 ||
                cand.url.substringBefore("?").endsWith(".m3u8", ignoreCase = true) ||
                cand.url.contains(".m3u8", ignoreCase = true)

            if (primaryReferer.isNotBlank()) {
                emitLink(
                    url = cand.url,
                    label = "${cand.label} (Referer)",
                    referer = primaryReferer,
                    headers = mapOf(
                        "User-Agent" to USER_AGENT,
                        "Referer" to primaryReferer
                    ),
                    isM3u8 = isM3u8,
                    qualityHint = cand.qualityHint,
                    callback = callback
                )
            }
            emitLink(
                url = cand.url,
                label = "${cand.label} (Direct)",
                referer = "",
                headers = mapOf("User-Agent" to USER_AGENT),
                isM3u8 = isM3u8,
                qualityHint = cand.qualityHint,
                callback = callback
            )
            emittedFallback = true
        }

        return emittedFallback
    }

    private suspend fun probeCandidate(
        cand: MediaCandidate,
        primaryReferer: String,
        secondaryReferer: String,
        origin: String
    ): ProbeResult {
        val profiles = mutableListOf<Pair<String, Map<String, String>>>()
        if (primaryReferer.isNotBlank()) {
            profiles.add(primaryReferer to mapOf("User-Agent" to USER_AGENT, "Referer" to primaryReferer))
        }
        if (secondaryReferer.isNotBlank() && secondaryReferer != primaryReferer) {
            profiles.add(secondaryReferer to mapOf("User-Agent" to USER_AGENT, "Referer" to secondaryReferer))
        }
        profiles.add("" to mapOf("User-Agent" to USER_AGENT))
        if (primaryReferer.isNotBlank() && origin.isNotBlank()) {
            profiles.add(
                primaryReferer to mapOf(
                    "User-Agent" to USER_AGENT,
                    "Referer" to primaryReferer,
                    "Origin" to origin
                )
            )
        }

        val urlIsM3u8 = cand.forceM3u8 ||
            cand.url.substringBefore("?").endsWith(".m3u8", ignoreCase = true) ||
            cand.url.contains(".m3u8", ignoreCase = true)

        // Pass 1: Fast HEAD check
        for ((ref, hdrs) in profiles) {
            val resp = runCatching { app.head(cand.url, headers = hdrs, allowRedirects = true) }.getOrNull()
                ?: continue
            val code = resp.code
            val finalUrl = resp.url.ifBlank { cand.url }
            val ct = resp.headers["Content-Type"].orEmpty().lowercase()
            Log.d(TAG, "probe(HEAD) code=$code ct=$ct url=${cand.url} ref=$ref")
            runCatching { resp.okhttpResponse.close() }

            if (code in 200..299) {
                if (isBadMediaContentType(ct)) return ProbeResult.RejectNonMedia
                val isM3u8 = urlIsM3u8 || ct.contains("mpegurl") || ct.contains("m3u8") ||
                    finalUrl.substringBefore("?").endsWith(".m3u8", ignoreCase = true)
                return ProbeResult.Ok(finalUrl, ref, hdrs, isM3u8)
            }
        }

        // Pass 2: Range GET fallback (in case CDN blocks HEAD or signs GET-only)
        for ((ref, hdrs) in profiles) {
            val resp = runCatching {
                app.get(cand.url, headers = hdrs + ("Range" to "bytes=0-1"), allowRedirects = true)
            }.getOrNull() ?: continue
            val code = resp.code
            val finalUrl = resp.url.ifBlank { cand.url }
            val ct = resp.headers["Content-Type"].orEmpty().lowercase()
            Log.d(TAG, "probe(GET) code=$code ct=$ct url=${cand.url} ref=$ref")
            runCatching { resp.okhttpResponse.close() }

            if (code == 200 || code == 206) {
                if (isBadMediaContentType(ct)) return ProbeResult.RejectNonMedia
                val isM3u8 = urlIsM3u8 || ct.contains("mpegurl") || ct.contains("m3u8") ||
                    finalUrl.substringBefore("?").endsWith(".m3u8", ignoreCase = true)
                return ProbeResult.Ok(finalUrl, ref, hdrs, isM3u8)
            }
        }

        return ProbeResult.Failed
    }

    private suspend fun emitLink(
        url: String,
        label: String,
        referer: String,
        headers: Map<String, String>,
        isM3u8: Boolean,
        qualityHint: String,
        callback: (ExtractorLink) -> Unit
    ) {
        callback.invoke(
            newExtractorLink(
                source = name,
                name = label,
                url = url,
                type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = referer
                this.quality = parseQuality(qualityHint.ifBlank { url })
                this.headers = headers
            }
        )
    }

    private fun isBadMediaContentType(ct: String): Boolean {
        if (ct.isBlank()) return false
        return ct.startsWith("text/html") ||
            ct.startsWith("text/css") ||
            ct.startsWith("image/") ||
            ct.startsWith("font/") ||
            ct.contains("javascript") ||
            ct.startsWith("application/json")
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
            .replace("\\x2F", "/", ignoreCase = true)
            .replace("\\x3A", ":", ignoreCase = true)
            .replace("\\x3F", "?", ignoreCase = true)
            .replace("\\x26", "&", ignoreCase = true)
            .replace("\\x3D", "=", ignoreCase = true)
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

    private fun isStaticAssetUrl(url: String): Boolean {
        val path = url.substringBefore("?").substringBefore("#").lowercase()
        if (path.contains("/content/previews/") || path.contains("/thumbs/covers/")) return true
        return listOf(
            ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".ico",
            ".css", ".js", ".woff", ".woff2", ".ttf", ".json", ".srt", ".vtt"
        ).any { path.endsWith(it) }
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
            "fonts.googleapis", "cdn.jsdelivr", "cdnjs.cloudflare", "unpkg.com",
            "disqus.com", "disquscdn.com", "hentaigold", "waust.at",
            "cloudflareinsights", "doubleclick", "theporndude", "clarity.ms",
            "histats", "exoclick", "juicyads", "trafficjunky", "popads", "bidgear"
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

