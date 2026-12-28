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
        "section:random" to "Random",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=uncensored" to "Uncensored",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=4k-48fps" to "4K 48FPS",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=milf" to "Milf",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=maid" to "Maid",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=succubus" to "Succubus",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=elf" to "Elf",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=big-boobs" to "Big Boobs",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=bdsm" to "BDSM",
        "$mainUrl/search?order=recently-uploaded&tags%5B0%5D=tentacle" to "Tentacle"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val data = request.data

        // Homepage tab sections (#tabs-*)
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

            val pageUrl = "$mainUrl/$searchPath&page=$page"
            val doc = app.get(pageUrl).document
            val items = doc.parseEpisodeCards()
            return newHomePageResponse(
                HomePageList(request.name, items, isHorizontalImages = isHorizontal),
                doc.hasNextPage(page)
            )
        }

        // Homepage "Random" section (single page only)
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

        // Category / tag search URLs
        val url = if (page == 1) data else "$data&page=$page"
        val doc = app.get(url).document
        val items = doc.parseEpisodeCards()
        return newHomePageResponse(
            HomePageList(request.name, items),
            doc.hasNextPage(page)
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Site search form is POST /search with CSRF _token + live-search field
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

        // Fallback: Livewire URL query param (?s=) from nav-live-search
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val fallbackDoc = app.get("$mainUrl/search?s=$encoded").document
        return fallbackDoc.parseEpisodeCards()
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore("|")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst("h1")?.text()?.trim()
            ?: return null

        val poster = fixUrlNull(doc.selectFirst("meta[property=og:image]")?.attr("content"))
        val plot = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
        val tags = doc.select("a[href*='tags%5B0%5D='], a[href*='tags[0]=']")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags.ifEmpty { null }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        // Placeholder until the /hentai/<slug> watch page HTML / player API is provided.
        val doc = app.get(data).document
        var found = false

        doc.select("video source[src], video[src]").forEach { el ->
            val src = fixUrlNull(el.attr("src")) ?: return@forEach
            val type = if (src.contains(".m3u8", ignoreCase = true)) {
                ExtractorLinkType.M3U8
            } else {
                ExtractorLinkType.VIDEO
            }
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = src,
                    type = type
                ) {
                    this.referer = data
                    this.quality = Qualities.Unknown.value
                }
            )
            found = true
        }

        doc.select("iframe[src]").forEach { iframe ->
            val embed = fixUrlNull(iframe.attr("src")) ?: return@forEach
            if (loadExtractor(embed, data, subtitleCallback, callback)) {
                found = true
            }
        }

        return found
    }

    private fun Document.parseEpisodeCards(): List<SearchResponse> {
        return this.select("div.episode-item").mapNotNull { it.toSearchResult() }
    }

    private fun Document.hasNextPage(currentPage: Int): Boolean {
        return this.selectFirst("a[rel=next], a[href*=page=${currentPage + 1}]") != null
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a[href*='/hentai/']") ?: return null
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
