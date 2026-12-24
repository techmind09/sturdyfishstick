package com.sturdyfishstick.desisins

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class MyDesiProvider : MainAPI() {
    override var mainUrl = "https://www.mydesi98.com"
    override var name = "MyDesi"
    override val hasMainPage = true
    override var lang = "hi"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/page/" to "Latest",
        "$mainUrl/indian/page/" to "Indian",
        "$mainUrl/nri/page/" to "NRI",
        "$mainUrl/teen/page/" to "Teen",
        "$mainUrl/fingering/page/" to "Fingering",
        "$mainUrl/blowjob/page/" to "Blowjob",
        "$mainUrl/deepthroat/page/" to "Deepthroat",
        "$mainUrl/hardcore/page/" to "Hardcore",
        "$mainUrl/threesome/page/" to "Threesome",
        "$mainUrl/cuckold/page/" to "Cuckold",
        "$mainUrl/girlfriend/page/" to "Girlfriend",
        "$mainUrl/hotel/page/" to "Hotel",
        "$mainUrl/anal/page/" to "Anal",
        "$mainUrl/bangladeshi-girls/page/" to "Bangladeshi Girls",
        "$mainUrl/bengali-girls/page/" to "Bengali Girls",
        "$mainUrl/malayali-girls/page/" to "Malayali Girls",
        "$mainUrl/marathi-girls/page/" to "Marathi Girls",
        "$mainUrl/pakistani-girls/page/" to "Pakistani Girls",
        "$mainUrl/pussy-licking/page/" to "Pussy Licking",
        "$mainUrl/sri-lankan-girls/page/" to "Sri Lankan Girls",
        "$mainUrl/tamil-girls/page/" to "Tamil Girls",
        "$mainUrl/punjabi-girls/page/" to "Punjabi Girls",
        "$mainUrl/nepali-girls/page/" to "Nepali Girls"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) {
            request.data.removeSuffix("page/")
        } else {
            "${request.data}$page/"
        }
        val document = app.get(url).document
        val items = document.select("article.post").mapNotNull { it.toSearchResponse() }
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
        val titleElement = selectFirst("h2.entry-title a") ?: return null
        val title = titleElement.text().trim()
        val href = fixUrlNull(titleElement.attr("href")) ?: return null
        val posterUrl = fixUrlNull(
            selectFirst(".post-image img")?.let {
                it.attr("data-src").ifEmpty { it.attr("src") }
            }
        )

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("$mainUrl/?s=$query").document
        return document.select("article.post").mapNotNull { it.toSearchResponse() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document
        val title = document.selectFirst("h1.entry-title")?.text()?.trim() ?: return null
        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst(".post-image img")?.attr("src")
        )
        val description = document.selectFirst(".entry-content p")?.text()?.trim()
        val tags = document.select(".tags-links a").map { it.text().trim() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
            this.tags = tags
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val document = app.get(data).document
        var found = false

        // 1. Direct HTML5 <video> / <source> tags
        document.select("video source, video[src]").forEach { el ->
            val src = fixUrlNull(el.attr("src"))
            if (!src.isNullOrBlank()) {
                found = true
                callback.invoke(
                    newExtractorLink(
                        source = name,
                        name = "$name Direct",
                        url = src
                    ) {
                        this.referer = data
                        this.quality = Qualities.Unknown.value
                    }
                )
            }
        }

        // 2. Embedded iframes (for external players/extractors)
        document.select(".entry-content iframe").forEach { iframe ->
            val iframeUrl = fixUrlNull(
                iframe.attr("data-src").ifEmpty { iframe.attr("src") }
            )
            if (!iframeUrl.isNullOrBlank()) {
                if (loadExtractor(iframeUrl, data, subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        return found
    }
}
