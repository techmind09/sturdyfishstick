package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

class HstreamProvider : MainAPI() {
    override var mainUrl = "https://hstream.moe"
    override var name = "Hstream"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    private val horizontalTabs = setOf(
        "tabs-most-views",
        "tabs-most-likes",
        "tabs-popular-weekly",
        "tabs-popular-monthly"
    )

    override val mainPage = mainPageOf(
        "tab:tabs-recently-uploaded|search?order=recently-uploaded" to "Recently Uploaded",
        "tab:tabs-recently-released|search?order=recently-released" to "Recently Released",
        "tab:tabs-trending" to "Trending",
        "tab:tabs-most-views|search?order=view-count" to "Most Views",
        "tab:tabs-most-likes" to "Most Likes",
        "tab:tabs-popular-weekly" to "Popular Weekly",
        "tab:tabs-popular-monthly" to "Popular Monthly",
        "section:random" to "Random"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val data = request.data

        if (data.startsWith("tab:")) {
            val parts = data.removePrefix("tab:").split("|")
            val tabId = parts[0]
            val searchPath = parts.getOrNull(1)
            val isHorizontal = tabId in horizontalTabs

            if (page == 1) {
                val doc = app.get("$mainUrl/").document
                val items = doc.select("#$tabId div.episode-item")
                    .mapNotNull { it.toSearchResult() }
                return newHomePageResponse(
                    HomePageList(request.name, items, isHorizontalImages = isHorizontal),
                    searchPath != null
                )
            }

            if (searchPath == null) {
                return newHomePageResponse(
                    HomePageList(request.name, emptyList(), isHorizontalImages = isHorizontal),
                    false
                )
            }

            val sep = if (searchPath.contains("?")) "&" else "?"
            val doc = app.get("$mainUrl/$searchPath${sep}page=$page").document
            val items = doc.parseEpisodeCards()
            return newHomePageResponse(
                HomePageList(request.name, items, isHorizontalImages = isHorizontal),
                doc.hasNextPage(page)
            )
        }

        if (data == "section:random") {
            if (page > 1) {
                return newHomePageResponse(HomePageList(request.name, emptyList()), false)
            }
            val doc = app.get("$mainUrl/").document
            val randomBlock = doc.selectFirst("main")
                ?.children()
                ?.firstOrNull { block ->
                    block.children().firstOrNull { it.tagName() == "p" }
                        ?.text()?.trim()?.startsWith("Random", ignoreCase = true) == true
                }
            val items = randomBlock?.select("div.episode-item")
                ?.mapNotNull { it.toSearchResult() }
                .orEmpty()
            return newHomePageResponse(HomePageList(request.name, items), false)
        }

        val sep = if (data.contains("?")) "&" else "?"
        val doc = app.get("$data${sep}page=$page").document
        val items = doc.parseEpisodeCards()
        return newHomePageResponse(
            HomePageList(request.name, items),
            doc.hasNextPage(page)
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val postResults = runCatching {
            val homeResp = app.get("$mainUrl/")
            val token = homeResp.document.selectFirst("input[name=_token]")?.attr("value")
            if (token.isNullOrBlank()) return@runCatching emptyList()

            val resp = app.post(
                url = "$mainUrl/search",
                data = mapOf(
                    "_token" to token,
                    "live-search" to trimmed
                ),
                headers = mapOf("Referer" to "$mainUrl/"),
                cookies = homeResp.cookies,
                allowRedirects = true
            )
            resp.document.parseEpisodeCards()
        }.getOrDefault(emptyList())

        if (postResults.isNotEmpty()) return postResults

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return app.get("$mainUrl/search?s=$encoded").document.parseEpisodeCards()
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document

        val title = doc.selectFirst("h1 a, h1")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.substringBefore("|")?.trim()
            ?: return null

        val poster = fixUrlNull(
            doc.selectFirst("video[data-poster]")?.attr("data-poster")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
        )

        val plot = doc.selectFirst("h2:contains(Description) + p")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val tags = doc.select("h2:contains(Genres) + div a")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val recommendations = doc.select("p:contains(More from) + div li")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags.ifEmpty { null }
            this.recommendations = recommendations.ifEmpty { null }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val doc = app.get(data).document
        var found = false

        doc.select("video source[src]").forEach { source ->
            val src = fixUrlNull(source.attr("src")) ?: return@forEach
            val sizeAttr = source.attr("size").trim()
            val mode = source.attr("mode").trim().lowercase()

            val quality = when (sizeAttr) {
                "2160" -> Qualities.P2160.value
                "1081", "1080" -> Qualities.P1080.value
                "720" -> Qualities.P720.value
                "480" -> Qualities.P480.value
                else -> getQualityFromString(sizeAttr)
            }

            val label = when (sizeAttr) {
                "1081" -> "$name 1080p48"
                "" -> name
                else -> "$name ${sizeAttr}p"
            }

            val linkType = when {
                mode == "mpd" || src.contains(".mpd", ignoreCase = true) -> ExtractorLinkType.DASH
                src.contains(".m3u8", ignoreCase = true) -> ExtractorLinkType.M3U8
                else -> ExtractorLinkType.VIDEO
            }

            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = label,
                    url = src,
                    type = linkType
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = quality
                }
            )
            found = true
        }

        doc.select("a[href$='.ass'], a[href$='.vtt'], a[href$='.srt']").forEach { sub ->
            val subUrl = fixUrlNull(sub.attr("href")) ?: return@forEach
            val langLabel = sub.text().trim().ifEmpty { "English" }
            subtitleCallback.invoke(SubtitleFile(langLabel, subUrl))
        }

        if (!found) {
            doc.select("iframe[src]").forEach { iframe ->
                val embed = fixUrlNull(iframe.attr("src")) ?: return@forEach
                if (loadExtractor(embed, data, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        return found
    }

    private fun Document.parseEpisodeCards(): List<SearchResponse> =
        select("div.episode-item").mapNotNull { it.toSearchResult() }

    private fun Document.hasNextPage(currentPage: Int): Boolean =
        selectFirst("a[rel=next], a[href*=page=${currentPage + 1}]") != null

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = selectFirst("a[href*='/hentai/']") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null
        val img = anchor.selectFirst("img")

        val title = anchor.selectFirst("h3")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: img?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val posterUrl = fixUrlNull(img?.attr("src"))
        val badgeText = anchor.select("div.rounded-full")
            .joinToString(" ") { it.text().trim() }
            .lowercase()

        val quality = when {
            badgeText.contains("4k") -> getQualityFromString("4k")
            badgeText.contains("fhd") || badgeText.contains("1080") -> getQualityFromString("1080p")
            badgeText.contains("hd") || badgeText.contains("720") -> getQualityFromString("720p")
            else -> null
        }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = quality
        }
    }
}

