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

    private val imageHeaders by lazy {
        mapOf(
            "Referer" to "$mainUrl/",
            "User-Agent" to USER_AGENT
        )
    }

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

    private fun Element?.getImageAttr(): String? {
        if (this == null) return null
        val raw = attr("data-src")
            .ifBlank { attr("data-lazy-src") }
            .ifBlank { attr("data-original") }
            .ifBlank { attr("src") }
            .trim()
        return fixUrlNull(raw.takeIf { it.isNotBlank() && !it.startsWith("data:") })
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val linkTag = this.selectFirst("a") ?: return null
        val href = fixUrlNull(linkTag.attr("href")) ?: return null
        val title = this.selectFirst("header.entry-header span")?.text()?.trim()
            ?: linkTag.attr("title").trim()
        if (title.isBlank()) return null

        val posterUrl = this.selectFirst("img").getImageAttr()

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = imageHeaders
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

        val poster = document.selectFirst(
            "img.wp-post-image, .inner-thumbnail img, .post-thumbnail img, .responsive-player img"
        ).getImageAttr() ?: fixUrlNull(
            document.selectFirst("meta[property=og:image], meta[name=twitter:image]")
                ?.attr("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        )

        val description = document.selectFirst(".video-description .desc-more, .video-description, meta[name=description]")
            ?.let { it.attr("content").ifBlank { it.text() } }
            ?.trim()

        val tags = document.select(".tags-list a, a[rel=tag]").map { it.text().trim() }.filter { it.isNotBlank() }

        val recommendations = document.select(".under-video-block article.loop-video, .related-videos article.loop-video")
            .mapNotNull { it.toSearchResult() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.posterHeaders = imageHeaders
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

        document.select(".responsive-player iframe, .myiframe iframe, iframe.responsive-iframe")
            .filterNot { it.closest(".outstream-ad-overlay") != null }
            .forEach { iframe ->
                val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
                if (src.isNotBlank()) embedUrls.add(fixUrl(src))
            }

        document.select("#sourcetabs a").forEach { tab ->
            val href = tab.attr("data-src").ifBlank { tab.attr("href") }
            if (href.isNotBlank() && !href.startsWith("#")) {
                val fixed = fixUrl(href)
                if (fixed.startsWith(mainUrl) && fixed != data) {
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

