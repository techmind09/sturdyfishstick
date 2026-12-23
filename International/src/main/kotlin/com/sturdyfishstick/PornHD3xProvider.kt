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
import java.net.URLEncoder

class PornHD3xProvider : MainAPI() {
    override var mainUrl = "https://www9.pornhd3x.tv"
    override var name = "PornHD3x"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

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
        "$mainUrl/category/milf-hunter" to "Milf Hunter",
        "$mainUrl/category/big-naturals" to "Big Naturals",
        "$mainUrl/category/fake-taxi" to "Fake Taxi",
        "$mainUrl/category/public-pickups" to "Public Pickups",
        "$mainUrl/category/bang-bus" to "Bang Bus"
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

        val document = app.get(url, referer = "$mainUrl/").document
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

            val document = app.get(searchUrl, referer = "$mainUrl/").document
            val pageItems = document.select("div.movies-list > div.ml-item")
                .mapNotNull { it.toSearchResponse() }
            if (pageItems.isEmpty()) break
            results.addAll(pageItems)
        }

        return results.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url, referer = "$mainUrl/").document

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

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var foundLinks = false
        val seenUrls = mutableSetOf<String>()

        suspend fun emitStream(rawUrl: String, label: String = name, refererUrl: String = data) {
            val cleanUrl = fixUrl(rawUrl.trim())
            if (cleanUrl.isBlank() || cleanUrl.startsWith("blob:") || !seenUrls.add(cleanUrl)) return
            if (cleanUrl.contains("trafficdeposit.com") || cleanUrl.contains("flixcdn.com") || cleanUrl.contains("tsyndicate.com")) return

            when {
                cleanUrl.contains(".m3u8", ignoreCase = true) -> {
                    val m3u8Links = M3u8Helper.generateM3u8(
                        source = label,
                        streamUrl = cleanUrl,
                        referer = refererUrl,
                        headers = mapOf("Referer" to refererUrl)
                    )
                    if (m3u8Links.isNotEmpty()) {
                        m3u8Links.forEach {
                            callback.invoke(it)
                            foundLinks = true
                        }
                    } else {
                        callback.invoke(
                            newExtractorLink(
                                source = label,
                                name = label,
                                url = cleanUrl,
                                type = ExtractorLinkType.M3U8
                            ) {
                                this.referer = refererUrl
                                this.quality = Qualities.P720.value
                            }
                        )
                        foundLinks = true
                    }
                }

                cleanUrl.contains(".mp4", ignoreCase = true) -> {
                    callback.invoke(
                        newExtractorLink(
                            source = label,
                            name = label,
                            url = cleanUrl,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = refererUrl
                            this.quality = Qualities.P720.value
                        }
                    )
                    foundLinks = true
                }

                else -> {
                    if (loadExtractor(cleanUrl, refererUrl, subtitleCallback, callback)) {
                        foundLinks = true
                    }
                }
            }
        }

        val document = app.get(data, referer = "$mainUrl/").document

        // 1. Check direct iframe embed if already populated
        val iframeSrc = document.selectFirst("#iframe-embed")?.attr("src")?.trim().orEmpty()
        if (iframeSrc.isNotBlank()) {
            emitStream(iframeSrc, "$name Embed", data)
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
                    val jsText = app.get(jsUrl, referer = data).text
                    Regex("""["'](/ajax/[^"'?+\s]+)["']""").findAll(jsText).forEach { m ->
                        ajaxPaths.add(m.groupValues[1])
                    }
                    Regex("""https?://[^"'\s]+(?:\.m3u8|\.mp4)[^"'\s]*""").findAll(jsText).forEach { m ->
                        val candidate = m.value.replace("{id}", movieId).replace("\$id", movieId)
                        if (!candidate.contains("{") && !candidate.contains("$")) {
                            emitStream(candidate, name, data)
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
                        val body = runCatching {
                            app.get(
                                endpoint,
                                referer = data,
                                headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                            ).text
                        }.getOrNull() ?: continue

                        Regex("""https?:\\?/\\?/(?:\\/|[^"'\s<>\\])+(?:\.m3u8|\.mp4)(?:\\/|[^"'\s<>\\])*""")
                            .findAll(body)
                            .forEach { match ->
                                val unescaped = match.value.replace("\\/", "/")
                                emitStream(unescaped, "$name Server $sv", data)
                            }

                        Regex("""embed_url["']?\s*:\s*["']([^"']+)["']""")
                            .find(body)?.groupValues?.getOrNull(1)
                            ?.replace("\\/", "/")
                            ?.let { embed -> emitStream(embed, "$name Server $sv", data) }
                    }
                }
            }
        }

        // 4. WebViewResolver fallback: JWPlayer initializes and requests the HLS .m3u8 stream on page load
        if (!foundLinks) {
            val streamRegex = Regex(
                """^https?://(?!(?:[^/]*\.)?(?:tsyndicate|trafficdeposit|flixcdn|google|googletagmanager|yandex|facebook|cloudflareinsights|jwpcdn)\.)[^"'\s]+\.(?:m3u8|mp4)(?:\?[^"'\s]*)?$""",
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
            if (interceptedUrl != data && streamRegex.matches(interceptedUrl)) {
                emitStream(interceptedUrl, name, data)
            }
        }

        return foundLinks
    }
}
