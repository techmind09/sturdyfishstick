package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.loadExtractor
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLEncoder

class PornHD3xProvider : MainAPI() {
    override var mainUrl = "https://www9.pornhd3x.tv"
    override var name = "PornHD3x"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val BLOCKED_HOST_KEYWORDS = listOf(
            "trafficdeposit.com",
            "flixcdn.com",
            "tsyndicate.com",
            "doubleclick.net",
            "exoclick.com",
            "juicyads.",
            "vidthumb",
            "outstream",
            "jwpcdn.com",
            "cloudflareinsights.com",
            "googletagmanager.com",
            "mc.yandex.ru",
            "facebook.net"
        )
    }

    override val mainPage = mainPageOf(
        "$mainUrl/premium-porn-hd" to "Latest Videos",
        "$mainUrl/studio/brazzers" to "Brazzers",
        "$mainUrl/studio/realitykings" to "Reality Kings",
        "$mainUrl/studio/naughtyamerica" to "Naughty America",
        "$mainUrl/studio/bang-bros" to "Bang Bros",
        "$mainUrl/studio/mofos" to "Mofos",
        "$mainUrl/studio/blacked" to "Blacked",
        "$mainUrl/studio/vixen" to "Vixen",
        "$mainUrl/studio/teamskeet" to "TeamSkeet",
        "$mainUrl/studio/mylf" to "Mylf",
        "$mainUrl/studio/fakehub" to "FakeHub",
        "$mainUrl/studio/digitalplayground" to "Digital Playground",
        "$mainUrl/studio/nubilefilms" to "Nubile Films",
        "$mainUrl/studio/nubiles-porn" to "Nubiles-Porn",
        "$mainUrl/studio/horrorporn" to "Horror Porn",
        "$mainUrl/studio/perversefamily" to "Perverse Family",
        "$mainUrl/studio/netvideogirls" to "Net Video Girls",
        "$mainUrl/studio/babes" to "Babes"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = when {
            page == 1 && request.data.endsWith("/premium-porn-hd") -> "$mainUrl/"
            page == 1 -> request.data
            else -> "${request.data}/page-$page"
        }

        val document = app.get(url, referer = "$mainUrl/", headers = mapOf("User-Agent" to CHROME_UA)).document
        val items = document.select("div.movies-list > div.ml-item")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = items.isNotEmpty()
        )
    }

    private fun Element.toSearchResponse(): SearchResponse? {
        // Only match native cards (a.ml-mask), skipping injected ad blocks (.porn-videos-ads / a.ml-mask1)
        val anchor = selectFirst("a.ml-mask") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null
        if (href.contains("pornhd4k.net") || href.contains("javfun.me") || href.contains("pornhouse.me")) {
            return null
        }

        val title = anchor.attr("title").trim().ifEmpty {
            anchor.selectFirst("span.mli-info h2")?.text()?.trim() ?: return null
        }

        val imgEl = anchor.selectFirst("img")
        val rawPoster = imgEl?.attr("data-original")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: imgEl?.attr("src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val qualityText = anchor.selectFirst("span.mli-quality")?.text()?.trim()

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = getQualityFromString(qualityText)
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val results = mutableListOf<SearchResponse>()

        for (page in 1..2) {
            val searchUrl = if (page == 1) {
                "$mainUrl/search/$encoded"
            } else {
                "$mainUrl/search/$encoded/page-$page"
            }

            val document = app.get(searchUrl, referer = "$mainUrl/", headers = mapOf("User-Agent" to CHROME_UA)).document
            val pageItems = document.select("div.movies-list > div.ml-item")
                .mapNotNull { it.toSearchResponse() }
            if (pageItems.isEmpty()) break
            results.addAll(pageItems)
        }

        return results.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url, referer = "$mainUrl/", headers = mapOf("User-Agent" to CHROME_UA)).document

        val title = document.selectFirst("div.mvic-desc h3")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null

        val styleAttr = document.selectFirst("div.mvic-thumb")?.attr("style").orEmpty()
        val stylePoster = Regex("""url\(['"]?([^'")]+)['"]?\)""")
            .find(styleAttr)?.groupValues?.getOrNull(1)
        val metaPoster = document.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = fixUrlNull(stylePoster ?: metaPoster)

        val plot = document.selectFirst("div.mvic-desc div.desc")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val tags = document.select("div.mvici-left p a, div#mv-keywords a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val recommendations = document.select("div.mlw-related div.movies-list > div.ml-item")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags
            this.recommendations = recommendations
        }
    }

    private fun unescapeUrl(raw: String): String {
        return raw.trim()
            .replace("\\/", "/")
            .replace("\\u002F", "/")
            .replace("\\u002f", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
            .replace("\\u003d", "=")
            .replace("\\u003F", "?")
            .replace("\\u003f", "?")
            .replace("&amp;", "&")
    }

    private fun isBlockedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return BLOCKED_HOST_KEYWORDS.any { lower.contains(it) }
    }

    private fun getOrigin(url: String): String? = runCatching {
        val uri = URI(url)
        if (uri.scheme != null && uri.host != null) "${uri.scheme}://${uri.host}" else null
    }.getOrNull()

    private fun looksLikeErrorBody(prefix: String, contentType: String): Boolean {
        val ct = contentType.lowercase()
        if (ct.contains("text/html") || ct.contains("application/json")) return true
        val trimmed = prefix.trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
        if (trimmed.isEmpty()) return true
        return trimmed.startsWith("<!doc") ||
            trimmed.startsWith("<html") ||
            trimmed.startsWith("<head") ||
            trimmed.startsWith("<script") ||
            trimmed.startsWith("<?xml") ||
            trimmed.startsWith("{")
    }

    private data class ProbeResult(
        val url: String,
        val isHls: Boolean,
        val referer: String,
        val headers: Map<String, String>
    )

    /**
     * Probes stream URL with both no-referrer (matches <meta name="referrer" content="no-referrer">)
     * and page-referer profiles so ExoPlayer does not receive 403/HTML bytes (ERROR_CODE_PARSING_CONTAINER_MALFORMED 3001).
     */
    private suspend fun probeStream(
        url: String,
        refererUrl: String,
        cookieHeader: String? = null
    ): ProbeResult? {
        val origin = getOrigin(refererUrl)
        val isProbablyHls = url.contains(".m3u8", ignoreCase = true)

        val baseHeaders = mutableMapOf(
            "User-Agent" to CHROME_UA,
            "Accept" to "*/*"
        )
        if (!cookieHeader.isNullOrBlank()) {
            baseHeaders["Cookie"] = cookieHeader
        }

        val withRefHeaders = baseHeaders.toMutableMap().apply {
            if (!origin.isNullOrBlank()) put("Origin", origin)
        }

        // Try no-referrer first when the site uses meta no-referrer, then with referer + Origin
        val profiles = listOf(
            "" to baseHeaders.toMap(),
            refererUrl to withRefHeaders.toMap()
        )

        for ((candidateRef, candidateHeaders) in profiles) {
            val probeHeaders = if (isProbablyHls) {
                candidateHeaders
            } else {
                candidateHeaders + ("Range" to "bytes=0-1023")
            }

            val result = runCatching {
                val res = app.get(
                    url = url,
                    referer = candidateRef.ifBlank { null },
                    headers = probeHeaders
                )
                res.okhttpResponse.use { ok ->
                    if (!ok.isSuccessful) return@use null
                    val contentType = ok.header("Content-Type").orEmpty()
                    val peek = ok.peekBody(1024L).string()
                    val trimmed = peek.trimStart('\uFEFF', ' ', '\t', '\r', '\n')

                    val detectedHls = trimmed.startsWith("#EXTM3U")
                    if (detectedHls) {
                        return@use ProbeResult(
                            url = ok.request.url.toString().ifBlank { url },
                            isHls = true,
                            referer = candidateRef,
                            headers = candidateHeaders
                        )
                    }

                    // If URL claimed .m3u8 but body is not #EXTM3U, skip to avoid 3001
                    if (isProbablyHls) return@use null

                    // Reject HTML/JSON/XML/empty responses that cause ERROR_CODE_PARSING_CONTAINER_MALFORMED (3001)
                    if (looksLikeErrorBody(peek, contentType)) return@use null

                    // Skip tiny non-video stubs when total size is known
                    val contentRange = ok.header("Content-Range").orEmpty()
                    val totalSize = Regex("""/(\d+)$""").find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (totalSize != null && totalSize in 1L..49_999L) return@use null

                    ProbeResult(
                        url = ok.request.url.toString().ifBlank { url },
                        isHls = false,
                        referer = candidateRef,
                        headers = candidateHeaders
                    )
                }
            }.getOrNull()

            if (result != null) return result
        }

        return null
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var foundLinks = false
        val seenUrls = mutableSetOf<String>()

        suspend fun emitStream(
            rawUrl: String,
            label: String = name,
            refererUrl: String = data,
            cookieHeader: String? = null
        ) {
            val cleanUrl = fixUrl(unescapeUrl(rawUrl))
            if (cleanUrl.isBlank() || cleanUrl.startsWith("blob:") || isBlockedUrl(cleanUrl)) return
            if (!seenUrls.add(cleanUrl)) return

            if (cleanUrl.contains(".m3u8", ignoreCase = true) || cleanUrl.contains(".mp4", ignoreCase = true)) {
                val probe = probeStream(cleanUrl, refererUrl, cookieHeader) ?: return

                if (probe.isHls) {
                    val m3u8Headers = probe.headers.toMutableMap().apply {
                        if (probe.referer.isNotBlank()) put("Referer", probe.referer)
                    }
                    val m3u8Links = runCatching {
                        M3u8Helper.generateM3u8(
                            source = label,
                            streamUrl = probe.url,
                            referer = probe.referer,
                            headers = m3u8Headers
                        )
                    }.getOrDefault(emptyList())

                    if (m3u8Links.isNotEmpty()) {
                        m3u8Links.forEach { link ->
                            callback.invoke(link)
                            foundLinks = true
                        }
                    } else {
                        callback.invoke(
                            newExtractorLink(
                                source = label,
                                name = label,
                                url = probe.url,
                                type = ExtractorLinkType.M3U8
                            ) {
                                this.referer = probe.referer
                                this.headers = probe.headers
                                this.quality = Qualities.P720.value
                            }
                        )
                        foundLinks = true
                    }
                } else {
                    callback.invoke(
                        newExtractorLink(
                            source = label,
                            name = label,
                            url = probe.url,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = probe.referer
                            this.headers = probe.headers
                            this.quality = Qualities.P720.value
                        }
                    )
                    foundLinks = true
                }
            } else {
                if (runCatching { loadExtractor(cleanUrl, refererUrl, subtitleCallback, callback) }.getOrDefault(false)) {
                    foundLinks = true
                }
            }
        }

        val pageResponse = app.get(data, referer = "$mainUrl/", headers = mapOf("User-Agent" to CHROME_UA))
        val document = pageResponse.document
        val pageCookies = pageResponse.cookies.takeIf { it.isNotEmpty() }
            ?.entries?.joinToString("; ") { "${it.key}=${it.value}" }

        // 1. Check direct iframe embed if already populated
        val iframeSrc = document.selectFirst("#iframe-embed")?.attr("src")?.trim().orEmpty()
        if (iframeSrc.isNotBlank()) {
            emitStream(iframeSrc, "$name Embed", data, pageCookies)
        }

        // 2. Extract movie UUID and server IDs (#uuid / var movie / #list-eps)
        val movieId = document.selectFirst("#uuid")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }
            ?: Regex("""id\s*:\s*["']([A-Za-z0-9_-]+)["']""").find(document.html())?.groupValues?.getOrNull(1)

        val serverIds = document.select("#list-eps a.btn-eps")
            .mapNotNull { el ->
                el.attr("data-sv").trim().takeIf { it.isNotBlank() }
                    ?: Regex("""loadEpisode\(\s*(\d+)""").find(el.attr("onclick"))?.groupValues?.getOrNull(1)
            }
            .distinct()
            .ifEmpty { listOf("8", "7", "10", "14") }

        val escapedMediaUrlRegex = Regex(
            """https?:\\?/\\?/(?:\\/|\\u0026|\\u003[dDfF]|\\u002[fF]|[^"'\s<>\\])+(?:\.m3u8|\.mp4)(?:\\/|\\u0026|\\u003[dDfF]|\\u002[fF]|[^"'\s<>\\])*""",
            RegexOption.IGNORE_CASE
        )

        // 3. Inspect site player scripts (direct.js / ssl.js / fix.js) for AJAX endpoints
        if (!foundLinks && !movieId.isNullOrBlank()) {
            val scriptUrls = document.select("script[src]")
                .map { fixUrl(it.attr("src")) }
                .filter {
                    it.contains("direct.js") || it.contains("ssl.js") || it.contains("fix.js")
                }

            val ajaxPaths = mutableSetOf<String>()
            for (jsUrl in scriptUrls) {
                runCatching {
                    val jsText = app.get(jsUrl, referer = data, headers = mapOf("User-Agent" to CHROME_UA)).text
                    Regex("""["'](/ajax/[^"'?+\s]+)["']""").findAll(jsText).forEach { m ->
                        ajaxPaths.add(m.groupValues[1])
                    }
                    escapedMediaUrlRegex.findAll(jsText).forEach { m ->
                        val candidate = unescapeUrl(m.value).replace("{id}", movieId).replace("\$id", movieId)
                        if (!candidate.contains("{") && !candidate.contains("$")) {
                            emitStream(candidate, name, data, pageCookies)
                        }
                    }
                }
            }

            if (ajaxPaths.isEmpty()) {
                ajaxPaths.addAll(
                    listOf(
                        "/ajax/movie_embed",
                        "/ajax/movie_sources",
                        "/ajax/v2_get_sources"
                    )
                )
            }

            for (path in ajaxPaths) {
                if (foundLinks) break
                for (sv in serverIds) {
                    if (foundLinks) break
                    val cleanPath = path.trimEnd('/')
                    val endpoints = listOf(
                        "$mainUrl$cleanPath/$movieId",
                        "$mainUrl$cleanPath/$movieId/$sv",
                        "$mainUrl$cleanPath?id=$movieId&sv=$sv"
                    )
                    for (endpoint in endpoints) {
                        if (foundLinks) break
                        val body = runCatching {
                            app.get(
                                endpoint,
                                referer = data,
                                headers = mapOf(
                                    "User-Agent" to CHROME_UA,
                                    "X-Requested-With" to "XMLHttpRequest"
                                )
                            ).text
                        }.getOrNull() ?: continue

                        escapedMediaUrlRegex.findAll(body).forEach { match ->
                            emitStream(match.value, "$name Server $sv", data, pageCookies)
                        }

                        Regex("""embed_url["']?\s*:\s*["']([^"']+)["']""")
                            .find(body)?.groupValues?.getOrNull(1)
                            ?.let { embed -> emitStream(embed, "$name Server $sv", data, pageCookies) }
                    }
                }
            }
        }

        // 4. WebViewResolver fallback: JWPlayer initializes and requests the HLS .m3u8 stream on page load
        if (!foundLinks) {
            val streamRegex = Regex(
                """^https?://(?!(?:[^/]*\.)?(?:tsyndicate|trafficdeposit|flixcdn|google|googletagmanager|yandex|facebook|cloudflareinsights|jwpcdn|doubleclick|exoclick|juicyads)\.)[^"'\s]+\.(?:m3u8|mp4)(?:\?[^"'\s]*)?$""",
                RegexOption.IGNORE_CASE
            )

            val resolved = app.get(
                data,
                referer = "$mainUrl/",
                interceptor = WebViewResolver(
                    interceptUrl = streamRegex,
                    useOkhttp = false,
                    timeout = 20_000L
                )
            )

            val interceptedUrl = resolved.url
            val wvCookies = resolved.cookies.takeIf { it.isNotEmpty() }
                ?.entries?.joinToString("; ") { "${it.key}=${it.value}" }
                ?: pageCookies

            if (interceptedUrl != data && streamRegex.matches(interceptedUrl)) {
                emitStream(interceptedUrl, name, data, wvCookies)
            }
        }

        return foundLinks
    }
}
