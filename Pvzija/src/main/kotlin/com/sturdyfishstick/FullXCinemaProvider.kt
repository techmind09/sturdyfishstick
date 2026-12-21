package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class FullXCinemaProvider : MainAPI() {
    override var mainUrl = "https://fullxcinema.com"
    override var name = "FullXCinema"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val vpnStatus = VPNStatus.MightBeNeeded
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        // Filters
        "/?filter=latest" to "Latest Videos",
        "/?filter=most-viewed" to "Most Viewed",
        "/?filter=popular" to "Popular Videos",
        "/?filter=longest" to "Longest Videos",
        "/?filter=random" to "Random Videos",

        // All Official Categories
        "/category/porn-movies-online/" to "Porn Movies Online",
        "/category/celebrity-porn-movies/" to "Celebrity Porn Movies",
        "/category/celebrity-porn-videos/" to "Celebrity Porn Videos",
        "/category/celebrity-sex-tape/" to "Celebrity Sex Tape",
        "/category/nude-movies/" to "Nude Movies",
        "/?cat=658" to "TV Show Sex",

        // Popular Tag Categories
        "/tag/full-length-porn-movies/" to "Full Length Porn Movies",
        "/tag/plot-based/" to "Plot Based",
        "/tag/lesbian-sex/" to "Lesbian Sex",
        "/tag/hardcore-sex/" to "Hardcore Sex",
        "/tag/erotic-movies-online/" to "Erotic Movies",
        "/tag/softcore-movies/" to "Softcore Movies",
        "/tag/adult-comedy-movies/" to "Adult Comedy",
        "/tag/18-movies-online/" to "18+ Movies",
        "/tag/vintage-adult-movies/" to "Vintage Adult",
        "/tag/classic-porn-movies/" to "Classic Porn",
        "/tag/porn-parody-movies/" to "Porn Parody",
        "/tag/cat3movie/" to "Cat 3 Movies"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val parts = request.data.split("?", limit = 2)
        val basePath = parts[0].trimEnd('/')
        val queryPart = parts.getOrNull(1)

        val url = when {
            page == 1 && queryPart != null -> "$mainUrl$basePath/?$queryPart"
            page == 1 -> "$mainUrl$basePath/"
            queryPart != null && queryPart.startsWith("cat=") -> "$mainUrl/?$queryPart&paged=$page"
            queryPart != null -> "$mainUrl$basePath/page/$page/?$queryPart"
            else -> "$mainUrl$basePath/page/$page/"
        }

        val document = app.get(url).document
        val items = document.select("div.videos-list article.thumb-block")
            .mapNotNull { it.toSearchResult() }

        val hasNext = document.selectFirst("link[rel=next]") != null ||
            document.select("div.pagination a:contains(Next)").isNotEmpty()

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = hasNext
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a") ?: return null
        val href = fixUrl(anchor.attr("href").ifBlank { return null })
        val title = anchor.attr("title").ifBlank {
            this.selectFirst("header.entry-header span")?.text()
        }?.trim() ?: return null

        val img = this.selectFirst("img.video-main-thumb") ?: this.selectFirst("img")
        val rawPoster = listOf(
            this.attr("data-main-thumb"),
            img?.attr("data-src"),
            img?.attr("data-lazy-src"),
            img?.attr("data-original"),
            img?.attr("src")
        ).firstOrNull { !it.isNullOrBlank() && !it.startsWith("data:image") }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = mapOf("Referer" to "$mainUrl/")
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val document = app.get("$mainUrl/?s=$encodedQuery").document
        return document.select("div.videos-list article.thumb-block")
            .mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("h1.entry-title")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: "Unknown"

        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst("div.video-player video")?.attr("poster")
        )

        val description = document.selectFirst("div.video-description")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val tags = document.select("div.tags-list a, div#video-actors a, a[rel=tag]")
            .mapNotNull { it.text().trim().takeIf { t -> t.isNotBlank() } }
            .distinct()

        val year = Regex("""\((\d{4})\)""").find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val recommendations = document.select("div.under-video-block article.thumb-block, div.videos-list article.thumb-block")
            .mapNotNull { it.toSearchResult() }
            .filter { it.url != url }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.posterHeaders = mapOf("Referer" to "$mainUrl/")
            this.plot = description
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
        val document = app.get(data).document
        val candidateUrls = linkedSetOf<String>()

        // RetroTube schema meta tags
        document.select("meta[itemprop=embedURL], meta[itemprop=contentURL]").forEach { meta ->
            meta.attr("content").takeIf { it.isNotBlank() }?.let { candidateUrls.add(fixUrl(it)) }
        }

        // Player & custom responsive iframes
        document.select("div.responsive-player iframe, div.myiframe iframe, iframe.responsive-iframe, div.video-player iframe, article iframe").forEach { iframe ->
            val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
            if (src.isNotBlank() && !isAdUrl(src)) {
                candidateUrls.add(fixUrl(src))
            }
        }

        // Custom #sourcetabs links
        document.select("#sourcetabs a[href], div.video-player a[href]").forEach { a ->
            val href = a.attr("href")
            if (href.isNotBlank() && !href.startsWith("#") && !isAdUrl(href)) {
                candidateUrls.add(fixUrl(href))
            }
        }

        // Direct HTML5 video sources
        document.select("video source[src], video[src]").forEach { source ->
            val src = source.attr("src")
            if (src.isNotBlank()) {
                candidateUrls.add(fixUrl(src))
            }
        }

        var found = false
        for (link in candidateUrls) {
            if (link.contains(".m3u8", ignoreCase = true) || link.contains(".mp4", ignoreCase = true)) {
                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = this.name,
                        url = link,
                        type = if (link.contains(".m3u8", ignoreCase = true)) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                    ) {
                        this.referer = "$mainUrl/"
                        this.quality = Qualities.Unknown.value
                    }
                )
                found = true
            } else {
                val loaded = loadExtractor(link, data, subtitleCallback, callback)
                if (loaded) found = true
            }
        }

        return found
    }

    private fun isAdUrl(url: String): Boolean {
        val blocked = listOf(
            "magsrv.com",
            "realsrv.com",
            "exoclick",
            "tsyndicate",
            "trafficjunky",
            "juicyads",
            "riperequest",
            "diagramjawlineunhappy",
            "cloudflareinsights",
            "google.com",
            "facebook.com"
        )
        return blocked.any { url.contains(it, ignoreCase = true) }
    }
}
