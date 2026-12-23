package com.sturdyfishstick

import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLEncoder

class PornHd3xProvider : MainAPI() {
    // Active mirror from saved HTML; update if domain rotates
    override var mainUrl = "https://www9.pornhd3x.tv"
    override var name = "PornHD3x"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val TAG = "PornHD3x"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"

        private val defaultHeaders = mapOf(
            "User-Agent" to USER_AGENT,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )

        private const val BLOCKED_HOSTS =
            """(?:tsyndicate|trafficdeposit|flixcdn|jwpcdn|pornhd4k|cloudflareinsights|google-analytics|googletagmanager|mc\.yandex|facebook)"""

        // Match real .m3u8 / .mp4 playlists while skipping ads, hover previews, static assets, and /pplaylists/ segments
        private val streamInterceptRegex = Regex(
            """^https?://(?!(?:[^/]*\.)?$BLOCKED_HOSTS\.)(?!.*(?:/pplaylists/|vidthumb|heat-preview|/preview/|\.(?:js|css|png|jpe?g|webp|gif|svg|woff2?|ttf|ico)(?:\?|$))).*(?:\.(?:m3u8|mp4)(?:\?|$)|/m3u8\b|/gethls\b|/playlist\b)""",
            RegexOption.IGNORE_CASE
        )

        private val inlineStreamRegex = Regex(
            """['"]((?:https?:)?//[^'"\s]+\.(?:m3u8|mp4)(?:\?[^'"\s]*)?)['"]""",
            RegexOption.IGNORE_CASE
        )

        private val bgUrlRegex = Regex("""url\(\s*['"]?([^'")]+)['"]?\s*\)""")
    }

    private data class StreamProbe(
        val isPlayable: Boolean,
        val finalUrl: String,
        val isHls: Boolean,
        val isMasterPlaylist: Boolean,
        val m3u8Body: String,
        val headers: Map<String, String>,
        val referer: String,
        val statusInfo: String
    )

    private data class HeaderAttempt(
        val label: String,
        val headers: Map<String, String>,
        val referer: String
    )

    override val mainPage = mainPageOf(
        "$mainUrl/porn-hd-free-full-1080-720" to "Full HD Movies",
        "$mainUrl/studio/brazzers" to "Brazzers",
        "$mainUrl/studio/bang-bros" to "Bang Bros",
        "$mainUrl/studio/naughtyamerica" to "Naughty America",
        "$mainUrl/studio/realitykings" to "Reality Kings",
        "$mainUrl/studio/mofos" to "Mofos",
        "$mainUrl/studio/blacked" to "Blacked",
        "$mainUrl/studio/vixen" to "Vixen",
        "$mainUrl/studio/teamskeet" to "TeamSkeet",
        "$mainUrl/studio/mylf" to "Mylf",
        "$mainUrl/studio/fakehub" to "FakeHub",
        "$mainUrl/studio/babes" to "Babes",
        "$mainUrl/studio/digitalplayground" to "Digital Playground",
        "$mainUrl/studio/nubilefilms" to "Nubile Films",
        "$mainUrl/studio/nubiles-porn" to "Nubiles Porn",
        "$mainUrl/studio/perversefamily" to "Perverse Family",
        "$mainUrl/category/bangbros-clips" to "Bangbros Clips",
        "$mainUrl/category/brazzers-exxtra" to "Brazzers Exxtra",
        "$mainUrl/category/real-wife-stories" to "Real Wife Stories",
        "$mainUrl/category/fake-taxi" to "Fake Taxi",
        "$mainUrl/category/dirty-masseur" to "Dirty Masseur",
        "$mainUrl/category/sneaky-sex" to "Sneaky Sex",
        "$mainUrl/category/pornstars-like-it-big" to "Pornstars Like It Big",
        "$mainUrl/category/milfs-like-it-big" to "Milfs Like It Big"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            "${request.data.trimEnd('/')}/?page=$page"
        }

        val doc = app.get(url, headers = defaultHeaders).document
        val items = doc.select("div.movies-list div.ml-item.item > a.ml-mask[href]")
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

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$mainUrl/search?keyword=$encoded"

        val doc = app.get(url, headers = defaultHeaders).document
        return doc.select("div.movies-list div.ml-item.item > a.ml-mask[href]")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }
    }

    private fun Element.toSearchResponse(): SearchResponse? {
        val href = fixUrlNull(this.attr("href")) ?: return null
        if (!href.contains("/movies/") || href.contains("pornhd4k.net", ignoreCase = true)) {
            return null
        }

        val title = this.attr("title").trim().takeIf { it.isNotBlank() }
            ?: this.selectFirst("span.mli-info h2")?.text()?.trim()
            ?: return null

        val imgEl = this.selectFirst("img.mli-thumb") ?: this.selectFirst("img")
        val rawPoster = imgEl?.attr("data-original")
            ?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: imgEl?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val qualityText = this.selectFirst("span.mli-quality")?.text()?.trim()
        val quality = when {
            qualityText.equals("4K", ignoreCase = true) -> SearchQuality.UHD
            qualityText.equals("HD", ignoreCase = true) -> SearchQuality.HD
            else -> null
        }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = quality
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url, headers = defaultHeaders).document

        val title = doc.selectFirst("div.mvic-desc h3")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: doc.selectFirst("ol.breadcrumb li.active")?.text()?.trim()
            ?: return null

        val mvicStyle = doc.selectFirst("div.mvic-thumb")?.attr("style").orEmpty()
        val stylePoster = bgUrlRegex.find(mvicStyle)?.groupValues?.getOrNull(1)?.trim()
        val poster = fixUrlNull(
            stylePoster?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
        )

        val plot = doc.selectFirst("div.mvic-desc div.desc")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val actors = doc.select("div.mvic-info div.mvici-left a[href*=/pornstar/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { Actor(it) }

        val studios = doc.select("ol.breadcrumb li a[href*=/studio/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }

        val keywords = doc.select("#mv-keywords a[href*=/tag/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }

        val tags = (studios + keywords).distinct()

        val recommendations = doc.select("div.mlw-related div.movies-list div.ml-item.item > a.ml-mask[href]")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags
            this.recommendations = recommendations
            if (actors.isNotEmpty()) {
                addActors(actors)
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val response = app.get(data, headers = defaultHeaders)
        val html = response.text
        val doc = response.document

        val uuid = doc.selectFirst("input#uuid")?.attr("value")?.trim()
        Log.d(TAG, "loadLinks url=$data, uuid=$uuid")

        var foundAny = false

        // 1. Check embed iframe if populated
        val iframeUrl = fixUrlNull(doc.selectFirst("#iframe-embed")?.attr("src"))
        if (!iframeUrl.isNullOrBlank() && !iframeUrl.contains("tsyndicate", ignoreCase = true)) {
            Log.d(TAG, "Trying iframe extractor: $iframeUrl")
            foundAny = loadExtractor(iframeUrl, data, subtitleCallback, callback) || foundAny
        }

        // 2. Check inline HTML for direct stream URLs
        var cookieHeader = buildCookieHeader(response.cookies, mainUrl, data)
        val inlineUrls = inlineStreamRegex.findAll(html)
            .mapNotNull { fixUrlNull(it.groupValues[1]) }
            .filter { streamInterceptRegex.containsMatchIn(it) }
            .distinct()
            .toList()

        for (candidate in inlineUrls) {
            val probe = probeWithFallbacks(candidate, cookieHeader, emptyMap())
            Log.d(TAG, "Inline probe: ${probe.statusInfo} -> ${probe.finalUrl}")
            if (probe.isPlayable) {
                if (probe.isHls && !probe.isMasterPlaylist) {
                    probeFirstSegment(probe.finalUrl, probe.m3u8Body, probe.headers)
                }
                emitStream(probe, callback)
                foundAny = true
            }
        }

        if (foundAny) return true

        // 3. Fallback: WebViewResolver captures the real HLS playlist and its request headers
        var interceptedUrl: String? = null
        val capturedHeaders = LinkedHashMap<String, String>()
        var capturedBody = ""

        runCatching {
            val webRes = app.get(
                data,
                headers = defaultHeaders,
                interceptor = WebViewResolver(
                    interceptUrl = streamInterceptRegex,
                    useOkhttp = false,
                    timeout = 25_000L
                )
            )
            try {
                interceptedUrl = webRes.okhttpResponse.request.url.toString()
                webRes.okhttpResponse.request.headers.names().forEach { hName ->
                    val hVal = webRes.okhttpResponse.request.header(hName)
                    if (!hVal.isNullOrBlank() &&
                        !hName.equals("Host", ignoreCase = true) &&
                        !hName.equals("Content-Length", ignoreCase = true) &&
                        !hName.equals("Accept-Encoding", ignoreCase = true)
                    ) {
                        capturedHeaders[hName] = hVal
                    }
                }
                capturedBody = runCatching {
                    webRes.okhttpResponse.peekBody(256 * 1024).string()
                }.getOrDefault("")
            } finally {
                webRes.okhttpResponse.close()
            }
        }.onFailure {
            Log.e(TAG, "WebViewResolver error: ${it.message}")
        }

        Log.d(TAG, "WebView intercepted=$interceptedUrl, capturedHeaders=${capturedHeaders.keys}")

        if (!interceptedUrl.isNullOrBlank() && streamInterceptRegex.containsMatchIn(interceptedUrl!!)) {
            val targetUrl = interceptedUrl!!
            cookieHeader = buildCookieHeader(response.cookies, mainUrl, data, targetUrl)

            // If WebView response body is already a valid #EXTM3U playlist, use it directly first
            if (capturedBody.trimStart().startsWith("#EXTM3U")) {
                val mergedHeaders = LinkedHashMap<String, String>(capturedHeaders)
                if (mergedHeaders.keys.none { it.equals("User-Agent", true) }) {
                    mergedHeaders["User-Agent"] = USER_AGENT
                }
                if (mergedHeaders.keys.none { it.equals("Cookie", true) } && cookieHeader.isNotBlank()) {
                    mergedHeaders["Cookie"] = cookieHeader
                }
                val ref = mergedHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
                val isMaster = capturedBody.contains("#EXT-X-STREAM-INF", ignoreCase = true)

                Log.d(TAG, "Using captured #EXTM3U directly (master=$isMaster, len=${capturedBody.length})")
                if (!isMaster) {
                    probeFirstSegment(targetUrl, capturedBody, mergedHeaders)
                }

                emitStream(
                    StreamProbe(
                        isPlayable = true,
                        finalUrl = targetUrl,
                        isHls = true,
                        isMasterPlaylist = isMaster,
                        m3u8Body = capturedBody,
                        headers = mergedHeaders,
                        referer = ref,
                        statusInfo = "captured-m3u8"
                    ),
                    callback
                )
                return true
            }

            val probe = probeWithFallbacks(targetUrl, cookieHeader, capturedHeaders)
            Log.d(TAG, "Intercepted probe: ${probe.statusInfo} -> ${probe.finalUrl}")

            if (probe.isPlayable) {
                if (probe.isHls && !probe.isMasterPlaylist) {
                    probeFirstSegment(probe.finalUrl, probe.m3u8Body, probe.headers)
                }
                emitStream(probe, callback)
                return true
            }

            val fallbackRef = capturedHeaders.entries
                .firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
            val fallbackHeaders = buildMap {
                put("User-Agent", USER_AGENT)
                put("Accept", "*/*")
                if (fallbackRef.isNotBlank()) put("Referer", fallbackRef)
                if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
            }
            emitStream(
                StreamProbe(
                    isPlayable = true,
                    finalUrl = targetUrl,
                    isHls = targetUrl.contains(".m3u8", ignoreCase = true),
                    isMasterPlaylist = false,
                    m3u8Body = "",
                    headers = fallbackHeaders,
                    referer = fallbackRef,
                    statusInfo = "fallback"
                ),
                callback
            )
            return true
        }

        return false
    }

    private suspend fun emitStream(
        probe: StreamProbe,
        callback: (ExtractorLink) -> Unit
    ) {
        // Only run M3u8Helper on master playlists (#EXT-X-STREAM-INF).
        // Direct media playlists (like VOD with /pplaylists/<base64>) are passed straight to ExoPlayer.
        if (probe.isHls && probe.isMasterPlaylist) {
            val generated = runCatching {
                M3u8Helper.generateM3u8(
                    source = this.name,
                    streamUrl = probe.finalUrl,
                    referer = probe.referer,
                    headers = probe.headers
                )
            }.getOrDefault(emptyList())

            if (generated.isNotEmpty()) {
                generated.forEach(callback)
                return
            }
        }

        callback.invoke(
            newExtractorLink(
                source = this.name,
                name = this.name,
                url = probe.finalUrl,
                type = if (probe.isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = probe.referer
                this.quality = Qualities.Unknown.value
                this.headers = probe.headers
            }
        )
    }

    private suspend fun probeWithFallbacks(
        url: String,
        cookieHeader: String,
        capturedHeaders: Map<String, String>
    ): StreamProbe {
        val attempts = mutableListOf<HeaderAttempt>()

        if (capturedHeaders.isNotEmpty()) {
            val webMap = LinkedHashMap<String, String>(capturedHeaders)
            if (webMap.keys.none { it.equals("User-Agent", true) }) {
                webMap["User-Agent"] = USER_AGENT
            }
            if (webMap.keys.none { it.equals("Cookie", true) } && cookieHeader.isNotBlank()) {
                webMap["Cookie"] = cookieHeader
            }
            val ref = webMap.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
            attempts.add(HeaderAttempt("webview-headers", webMap, ref))
        }

        attempts.add(
            HeaderAttempt(
                label = "main-origin-ref",
                headers = buildMap {
                    put("User-Agent", USER_AGENT)
                    put("Referer", "$mainUrl/")
                    put("Origin", mainUrl)
                    put("Accept", "*/*")
                    if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
                },
                referer = "$mainUrl/"
            )
        )

        val playlistOrigin = buildOrigin(url)
        if (!playlistOrigin.isNullOrBlank() && !playlistOrigin.equals(mainUrl, ignoreCase = true)) {
            attempts.add(
                HeaderAttempt(
                    label = "playlist-origin-ref",
                    headers = buildMap {
                        put("User-Agent", USER_AGENT)
                        put("Referer", "$playlistOrigin/")
                        put("Origin", playlistOrigin)
                        put("Accept", "*/*")
                        if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
                    },
                    referer = "$playlistOrigin/"
                )
            )
        }

        attempts.add(
            HeaderAttempt(
                label = "no-ref",
                headers = buildMap {
                    put("User-Agent", USER_AGENT)
                    put("Accept", "*/*")
                    if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
                },
                referer = ""
            )
        )

        var lastProbe: StreamProbe? = null
        for (attempt in attempts) {
            val probe = probeStream(url, attempt.headers, attempt.referer, attempt.label)
            Log.d(TAG, "Probe [${attempt.label}]: ${probe.statusInfo}")
            if (probe.isPlayable) return probe
            lastProbe = probe
        }

        return lastProbe ?: StreamProbe(
            isPlayable = false,
            finalUrl = url,
            isHls = url.contains(".m3u8", ignoreCase = true),
            isMasterPlaylist = false,
            m3u8Body = "",
            headers = defaultHeaders,
            referer = "",
            statusInfo = "no-attempts"
        )
    }

    private suspend fun probeStream(
        url: String,
        headers: Map<String, String>,
        referer: String,
        label: String
    ): StreamProbe {
        return try {
            val isLikelyM3u8 = url.contains(".m3u8", ignoreCase = true)
            val requestHeaders = if (isLikelyM3u8) headers else headers + ("Range" to "bytes=0-1023")
            val res = app.get(url, headers = requestHeaders, allowRedirects = true)
            try {
                val code = res.code
                val finalUrl = res.okhttpResponse.request.url.toString()
                val contentType = res.headers["Content-Type"].orEmpty().lowercase()

                val bodyBytes = runCatching {
                    res.okhttpResponse.peekBody(if (isLikelyM3u8) 256 * 1024 else 1024).bytes()
                }.getOrDefault(ByteArray(0))

                val previewText = bodyBytes.take(512).toByteArray()
                    .toString(Charsets.UTF_8)
                    .trimStart()

                val isHls = contentType.contains("mpegurl") ||
                    previewText.startsWith("#EXTM3U") ||
                    finalUrl.contains(".m3u8", ignoreCase = true)

                val fullBody = if (isHls) bodyBytes.toString(Charsets.UTF_8) else ""
                val isMaster = isHls && fullBody.contains("#EXT-X-STREAM-INF", ignoreCase = true)

                val looksLikeHtmlOrJson =
                    previewText.startsWith("<!DOCTYPE", ignoreCase = true) ||
                        previewText.startsWith("<html", ignoreCase = true) ||
                        previewText.startsWith("{")

                val isInvalid = code !in 200..299 ||
                    contentType.contains("text/html") ||
                    contentType.contains("application/json") ||
                    looksLikeHtmlOrJson ||
                    (contentType.contains("text/plain") && !isHls)

                val snippetInfo = if (isInvalid && previewText.isNotBlank()) {
                    ", body=${previewText.replace("\\s+".toRegex(), " ").take(160)}"
                } else {
                    ""
                }

                StreamProbe(
                    isPlayable = !isInvalid,
                    finalUrl = finalUrl,
                    isHls = isHls,
                    isMasterPlaylist = isMaster,
                    m3u8Body = fullBody,
                    headers = headers,
                    referer = referer,
                    statusInfo = "$label HTTP $code, ref='${referer.ifBlank { "none" }}', CT=${contentType.ifBlank { "empty" }}, hls=$isHls, master=$isMaster$snippetInfo"
                )
            } finally {
                res.okhttpResponse.close()
            }
        } catch (t: Throwable) {
            StreamProbe(
                isPlayable = false,
                finalUrl = url,
                isHls = url.contains(".m3u8", ignoreCase = true),
                isMasterPlaylist = false,
                m3u8Body = "",
                headers = headers,
                referer = referer,
                statusInfo = "$label Exception: ${t.message}"
            )
        }
    }

    private suspend fun probeFirstSegment(
        playlistUrl: String,
        m3u8Body: String,
        headers: Map<String, String>
    ) {
        val rawFirstSeg = m3u8Body.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?: return

        val resolvedSegUrl = resolveSegmentUrl(playlistUrl, rawFirstSeg)
        val decodedUpstream = decodeProxySegmentUrl(resolvedSegUrl)
        Log.d(TAG, "First segment: $resolvedSegUrl | decodedUpstream=$decodedUpstream")

        runCatching {
            val res = app.get(
                resolvedSegUrl,
                headers = headers + ("Range" to "bytes=0-63"),
                allowRedirects = true
            )
            try {
                val bytes = runCatching { res.okhttpResponse.peekBody(64).bytes() }.getOrDefault(ByteArray(0))
                val ct = res.headers["Content-Type"].orEmpty()
                val hex = bytesToHex(bytes, 16)
                val looksTs = bytes.isNotEmpty() && bytes[0] == 0x47.toByte() &&
                    !(bytes.size >= 4 && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() && bytes[3] == 0x38.toByte())
                Log.d(TAG, "Seg probe HTTP ${res.code}, CT=$ct, looksRawTS=$looksTs, magic=[$hex]")
            } finally {
                res.okhttpResponse.close()
            }
        }.onFailure {
            Log.e(TAG, "Seg probe error: ${it.message}")
        }
    }

    private fun resolveSegmentUrl(playlistUrl: String, segmentLine: String): String {
        return runCatching {
            URI(playlistUrl).resolve(segmentLine.trim()).toString()
        }.getOrElse {
            fixUrl(segmentLine.trim())
        }
    }

    private fun decodeProxySegmentUrl(segmentUrl: String): String? {
        val marker = "/pplaylists/"
        val idx = segmentUrl.indexOf(marker, ignoreCase = true)
        if (idx == -1) return null
        val encoded = segmentUrl.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('/')
            .trim()
        if (encoded.isBlank()) return null

        return runCatching {
            val decoded = Base64.decode(encoded, Base64.DEFAULT)
            String(decoded, Charsets.UTF_8).trim().takeIf { it.startsWith("http") }
        }.getOrNull() ?: runCatching {
            val decoded = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP)
            String(decoded, Charsets.UTF_8).trim().takeIf { it.startsWith("http") }
        }.getOrNull()
    }

    private fun buildOrigin(url: String): String? {
        return runCatching {
            val uri = URI(url)
            val scheme = uri.scheme ?: return@runCatching null
            val host = uri.host ?: return@runCatching null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$port"
        }.getOrNull()
    }

    private fun bytesToHex(bytes: ByteArray, limit: Int = 16): String {
        val count = minOf(bytes.size, limit)
        val sb = StringBuilder(count * 3)
        for (i in 0 until count) {
            if (i > 0) sb.append(' ')
            sb.append(String.format("%02X", bytes[i]))
        }
        return sb.toString()
    }

    private fun buildCookieHeader(
        responseCookies: Map<String, String>,
        vararg urls: String
    ): String {
        val merged = LinkedHashMap<String, String>()
        merged.putAll(responseCookies)
        try {
            val cm = CookieManager.getInstance()
            for (u in urls) {
                val raw = cm.getCookie(u) ?: continue
                raw.split(";").forEach { part ->
                    val idx = part.indexOf('=')
                    if (idx > 0) {
                        val k = part.substring(0, idx).trim()
                        val v = part.substring(idx + 1).trim()
                        if (k.isNotEmpty()) merged[k] = v
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}

