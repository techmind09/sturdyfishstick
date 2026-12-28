package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class HentaiPlayProvider : MainAPI() {
    override var mainUrl = "https://hentaiplay.net"
    override var name = "HentaiPlay"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "" to "Latest Episodes",
        "hentai/episodes/new-release/" to "New Hentai",
        "hentai/episodes/hentai-english-subbed/" to "English Subbed",
        "hentai/episodes/hentai-uncensored/" to "Uncensored",
        "hentai/episodes/hentai-raw/" to "RAW",
        "hentai/episodes/hentai-preview/" to "Previews",
        "?orderby=views" to "Most Viewed"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = when {
            request.data.isEmpty() -> {
                if (page == 1) "$mainUrl/" else "$mainUrl/page/$page/"
            }
            request.data.startsWith("?") -> {
                if (page == 1) "$mainUrl/${request.data}" else "$mainUrl/page/$page/${request.data}"
            }
            else -> {
                val cleanPath = request.data.trim('/')
                if (page == 1) "$mainUrl/$cleanPath/" else "$mainUrl/$cleanPath/page/$page/"
            }
        }

        val doc = app.get(url).document
        val items = doc.select("div.loop-content div.item").mapNotNull { it.toSearchResponse() }
        val hasNext = doc.selectFirst("a.nextpostslink, link[rel=next], .wp-pagenavi a.next") != null || items.size >= 20

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = hasNext
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val results = mutableListOf<SearchResponse>()

        for (page in 1..2) {
            val searchUrl = if (page == 1) {
                "$mainUrl/?s=$encodedQuery"
            } else {
                "$mainUrl/page/$page/?s=$encodedQuery"
            }

            val doc = app.get(searchUrl).document
            val items = doc.select("div.loop-content div.item").mapNotNull { it.toSearchResponse() }
            if (items.isEmpty()) break
            results.addAll(items)

            if (doc.selectFirst("a.nextpostslink, link[rel=next], .wp-pagenavi a.next") == null) break
        }

        return results.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document

        // Agar URL direct /episode-list/ series page ka hai
        if (url.contains("/episode-list/", ignoreCase = true)) {
            val seriesTitle = doc.selectFirst("h1.entry-title, h1.archive-title, h1")?.text()?.trim()
                ?: "HentaiPlay"
            val episodes = doc.select("div.loop-content div.item, div.nag div.item")
                .mapNotNull { it.toEpisode() }
                .reversed()
            val poster = episodes.firstOrNull()?.posterUrl
            val plot = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()

            return newTvSeriesLoadResponse(seriesTitle, url, TvType.NSFW, episodes) {
                this.posterUrl = poster
                this.plot = plot
            }
        }

        val pageTitle = doc.selectFirst("h1.entry-title")?.text()?.trim() ?: return null
        val poster = fixUrlNull(
            doc.selectFirst("meta[name=twitter:image]")?.attr("content")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
                ?: doc.selectFirst("div.thumb img")?.attr("src")
        )

        val plot = doc.select("div.seriesmeta p")
            .joinToString("\n\n") { it.text().trim() }
            .ifBlank { doc.selectFirst("meta[name=description]")?.attr("content")?.trim() }

        val tags = doc.select("#extras a")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }

        val year = doc.selectFirst("p.entry-meta span.time")?.text()?.let { timeText ->
            Regex("""\b(19|20)\d{2}\b""").find(timeText)?.value?.toIntOrNull()
        }

        val seriesAnchor = doc.selectFirst(
            "div.seriesmetatop a[href*=/episode-list/], div.seriesmeta a[href*=/episode-list/]"
        )
        val seriesUrl = fixUrlNull(seriesAnchor?.attr("href"))
        val seriesName = seriesAnchor?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val episodes = mutableListOf<Episode>()
        if (seriesUrl != null) {
            try {
                val seriesDoc = app.get(seriesUrl).document
                val parsedEpisodes = seriesDoc.select("div.loop-content div.item, div.nag div.item")
                    .mapNotNull { it.toEpisode() }
                    .reversed()
                episodes.addAll(parsedEpisodes)
            } catch (_: Exception) {
                // Series page fail hone par current episode fallback chalega
            }
        }

        if (episodes.isEmpty()) {
            val epNum = Regex("""Episode\s*(\d+)""", RegexOption.IGNORE_CASE)
                .find(pageTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
            episodes.add(
                newEpisode(url) {
                    this.name = pageTitle
                    this.episode = epNum
                    this.posterUrl = poster
                }
            )
        }

        val recommendations = doc.select("div.related-posts div.item")
            .mapNotNull { it.toSearchResponse() }

        val displayTitle = if (episodes.size > 1 && seriesName != null) seriesName else pageTitle

        return newTvSeriesLoadResponse(displayTitle, url, TvType.NSFW, episodes) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags
            this.year = year
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val doc = app.get(data).document
        val foundLinks = mutableSetOf<String>()
        var hasLinks = false

        // 1. Direct <video> / <source> (Source 1 - FluidPlayer / hentaiplanet.info)
        doc.select("div.vidcontent video source, div.vidcontent video, video#my-video source, video#my-video")
            .forEach { el ->
                val rawSrc = el.attr("src").trim()
                val videoUrl = fixUrlNull(rawSrc) ?: return@forEach
                if (videoUrl.isNotBlank() && !videoUrl.endsWith("//") && foundLinks.add(videoUrl)) {
                    val qualityLabel = el.attr("label").ifBlank {
                        el.attr("title").ifBlank {
                            el.attr("data-res").ifBlank { "Source 1" }
                        }
                    }
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name = "${this.name} - $qualityLabel",
                            url = videoUrl,
                            type = if (videoUrl.contains(".m3u8", ignoreCase = true)) {
                                ExtractorLinkType.M3U8
                            } else {
                                ExtractorLinkType.VIDEO
                            }
                        ) {
                            this.referer = "$mainUrl/"
                            this.quality = getQualityFromName(qualityLabel)
                        }
                    )
                    hasLinks = true
                }
            }

        // 2. Iframe embeds (Source 2 aur baaki tabs)
        doc.select("div.vidcontent iframe, div.su-tabs-panes iframe").forEach { iframe ->
            val rawSrc = iframe.attr("data-src").ifBlank { iframe.attr("src") }.trim()
            if (rawSrc.isBlank() || rawSrc == "//" || rawSrc == "/" || rawSrc.startsWith("about:")) {
                return@forEach
            }
            val iframeUrl = if (rawSrc.startsWith("//")) {
                "https:$rawSrc"
            } else {
                fixUrlNull(rawSrc) ?: return@forEach
            }

            // Ad iframes skip karein
            if (
                iframeUrl.contains("magsrv.com", ignoreCase = true) ||
                iframeUrl.contains("juicyads", ignoreCase = true) ||
                iframeUrl.contains("exoclick", ignoreCase = true)
            ) {
                return@forEach
            }

            if (foundLinks.add(iframeUrl)) {
                if (loadExtractor(iframeUrl, "$mainUrl/", subtitleCallback, callback)) {
                    hasLinks = true
                }
            }
        }

        // 3. Download tab button (agar valid video/host link ho)
        doc.select("div.vidcontent a.download, div.su-tabs-panes a.download").forEach { anchor ->
            val rawHref = anchor.attr("href").trim()
            if (rawHref.isBlank() || rawHref == "/" || rawHref == "#") return@forEach
            val dlUrl = fixUrlNull(rawHref) ?: return@forEach
            if (dlUrl == mainUrl || dlUrl == "$mainUrl/") return@forEach

            if (foundLinks.add(dlUrl)) {
                if (dlUrl.contains(".mp4", ignoreCase = true) || dlUrl.contains(".m3u8", ignoreCase = true)) {
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name = "${this.name} - Download",
                            url = dlUrl,
                            type = if (dlUrl.contains(".m3u8", ignoreCase = true)) {
                                ExtractorLinkType.M3U8
                            } else {
                                ExtractorLinkType.VIDEO
                            }
                        ) {
                            this.referer = "$mainUrl/"
                            this.quality = Qualities.Unknown.value
                        }
                    )
                    hasLinks = true
                } else if (loadExtractor(dlUrl, "$mainUrl/", subtitleCallback, callback)) {
                    hasLinks = true
                }
            }
        }

        // 4. Regex fallback inside .vidcontent for direct MP4/M3U8 links
        val vidHtml = doc.selectFirst("div.vidcontent")?.html().orEmpty()
        Regex("""https?://[^"'\s<>]+\.(?:mp4|m3u8)(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
            .findAll(vidHtml)
            .forEach { match ->
                val videoUrl = match.value
                if (foundLinks.add(videoUrl)) {
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name = "${this.name} - Direct",
                            url = videoUrl,
                            type = if (videoUrl.contains(".m3u8", ignoreCase = true)) {
                                ExtractorLinkType.M3U8
                            } else {
                                ExtractorLinkType.VIDEO
                            }
                        ) {
                            this.referer = "$mainUrl/"
                            this.quality = Qualities.Unknown.value
                        }
                    )
                    hasLinks = true
                }
            }

        return hasLinks
    }

    private fun Element.toSearchResponse(): SearchResponse? {
        val anchor = this.selectFirst("h2.entry-title a")
            ?: this.selectFirst("a.clip-link")
            ?: return null

        val title = anchor.text().trim().ifEmpty { anchor.attr("title").trim() }
        if (title.isEmpty()) return null

        val href = fixUrlNull(anchor.attr("href")) ?: return null
        val img = this.selectFirst("div.thumb img")
        val poster = fixUrlNull(
            img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("data-lazy-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")
        )

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = poster
        }
    }

    private fun Element.toEpisode(): Episode? {
        val anchor = this.selectFirst("h2.entry-title a")
            ?: this.selectFirst("a.clip-link")
            ?: return null

        val epTitle = anchor.text().trim().ifEmpty { anchor.attr("title").trim() }
        val epUrl = fixUrlNull(anchor.attr("href")) ?: return null
        val img = this.selectFirst("div.thumb img")
        val epThumb = fixUrlNull(
            img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("data-lazy-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")
        )

        val epNum = Regex("""Episode\s*(\d+)""", RegexOption.IGNORE_CASE)
            .find(epTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return newEpisode(epUrl) {
            this.name = epTitle
            this.episode = epNum
            this.posterUrl = epThumb
        }
    }
}
