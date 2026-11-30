package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import org.jsoup.nodes.Element
import java.net.URLEncoder

class JavSubbedProvider : MainAPI() {
    override var mainUrl = "https://javsubbed.net"
    override var name = "JavSubbed"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/?filter=latest" to "New Videos",
        "$mainUrl/?filter=most-viewed" to "Most Viewed",
        "$mainUrl/?filter=popular" to "Popular Videos",
        "$mainUrl/category/english-subbed/" to "English Subbed",
        "$mainUrl/category/censored/" to "Censored",
        "$mainUrl/category/uncensored/" to "Uncensored",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else if (request.data.contains("?filter=")) {
            val parts = request.data.split("?")
            "${parts[0].trimEnd('/')}/page/$page/?${parts[1]}"
        } else {
            "${request.data.trimEnd('/')}/page/$page/"
        }

        val document = app.get(url).document
        val items = document.select("article.loop-video").mapNotNull { it.toSearchResult() }
        val hasNext = document.selectFirst("div.pagination a.next, .pagination ul li a:contains(Next)") != null || items.isNotEmpty()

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
        val linkTag = this.selectFirst("a") ?: return null
        val href = fixUrlNull(linkTag.attr("href")) ?: return null
        val title = this.selectFirst("header.entry-header span")?.text()?.trim()
            ?: linkTag.attr("title").trim()
        if (title.isBlank()) return null

        val img = this.selectFirst("img")
        val posterUrl = fixUrlNull(
            img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")
        )

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$mainUrl/?s=$encoded"
        val document = app.get(url).document
        return document.select("article.loop-video").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("h1.entry-title")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: "Untitled"

        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst(".post-thumbnail img")?.let {
                    it.attr("data-src").ifBlank { it.attr("src") }
                }
        )

        val description = document.selectFirst(".video-description .desc-more, .video-description, meta[name=description]")
            ?.let { it.attr("content").ifBlank { it.text() } }
            ?.trim()

        val tags = document.select(".tags-list a, a[rel=tag]").map { it.text().trim() }.filter { it.isNotBlank() }

        val recommendations = document.select(".under-video-block article.loop-video, .related-videos article.loop-video")
            .mapNotNull { it.toSearchResult() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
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
        val document = app.get(data).document
        val embedUrls = linkedSetOf<String>()

        // 1. Main player ke iframes nikalo (ad overlay wale iframes skip karke)
        document.select(".responsive-player iframe, .myiframe iframe, iframe.responsive-iframe")
            .filterNot { it.closest(".outstream-ad-overlay") != null }
            .forEach { iframe ->
                val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
                if (src.isNotBlank()) embedUrls.add(fixUrl(src))
            }

        // 2. Agar #sourcetabs me multiple servers/links diye hon
        document.select("#sourcetabs a").forEach { tab ->
            val href = tab.attr("data-src").ifBlank { tab.attr("href") }
            if (href.isNotBlank() && !href.startsWith("#")) {
                val fixed = fixUrl(href)
                if (fixed.startsWith(mainUrl) && fixed != data) {
                    // Agar tab alag page/query (?v=2) kholta hai toh uska iframe fetch karo
                    runCatching {
                        val tabDoc = app.get(fixed).document
                        tabDoc.select(".responsive-player iframe, .myiframe iframe, iframe.responsive-iframe")
                            .filterNot { it.closest(".outstream-ad-overlay") != null }
                            .forEach { iframe ->
                                val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
                                if (src.isNotBlank()) embedUrls.add(fixUrl(src))
                            }
                    }
                } else {
                    embedUrls.add(fixed)
                }
            }
        }

        var found = false
        embedUrls.forEach { embedUrl ->
            if (loadExtractor(embedUrl, data, subtitleCallback, callback)) {
                found = true
            }
        }

        return found
    }
}
