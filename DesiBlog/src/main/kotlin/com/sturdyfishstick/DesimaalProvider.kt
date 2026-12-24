package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class FapnadoProvider : MainAPI() {
    override var mainUrl = "https://www.fapnado.com"
    override var name = "Fapnado"
    override val hasMainPage = true
    override var lang = "hi"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    // Sirf Indian section ke saare sort/filter tabs (Latest, Top Rated, Longest, Most Commented, Most Favourited, Most Viewed)
    override val mainPage = mainPageOf(
        "$mainUrl/tags/indian/?sort_by=post_date" to "Indian - Latest",
        "$mainUrl/tags/indian/?sort_by=rating" to "Indian - Top Rated",
        "$mainUrl/tags/indian/?sort_by=duration" to "Indian - Longest",
        "$mainUrl/tags/indian/?sort_by=most_commented" to "Indian - Most Commented",
        "$mainUrl/tags/indian/?sort_by=most_favourited" to "Indian - Most Favourited",
        "$mainUrl/tags/indian/" to "Indian - Most Viewed"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val baseUrl = request.data
        val url = if (page == 1) {
            baseUrl
        } else if (baseUrl.contains("?")) {
            val parts = baseUrl.split("?", limit = 2)
            "${parts[0].trimEnd('/')}/$page/?${parts[1]}"
        } else {
            "${baseUrl.trimEnd('/')}/$page/"
        }

        val document = app.get(url).document
        val home = document.select("div#list_videos_common_videos_list_items div.col, div.thumbs div.col")
            .mapNotNull { it.toSearchResult() }
        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = home,
                isHorizontalImages = true
            ),
            hasNext = home.isNotEmpty()
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a.thumb-link") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null
        if (!href.contains("fapnado.com/videos/")) return null

        val title = anchor.attr("title").ifBlank {
            this.selectFirst("span.description span.text")?.text()
        }?.trim() ?: return null

        val img = this.selectFirst("img.thumb-img")
        val posterUrl = fixUrlNull(img?.attr("src") ?: img?.attr("data-src"))

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val cleaned = query.trim().lowercase()
        val queryWithIndian = if (cleaned.contains("indian")) cleaned else "indian $cleaned"
        val encodedQuery = queryWithIndian.replace(Regex("\\s+"), "-")
        val url = "$mainUrl/search/$encodedQuery/"
        val document = app.get(url).document
        return document.select("div#list_videos_common_videos_list_items div.col, div.thumbs div.col")
            .mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document

        val title = document.selectFirst("h1.title-name")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null

        val poster = fixUrlNull(
            document.selectFirst("video#pll")?.attr("poster")
                ?: document.selectFirst("meta[property=og:image]")?.attr("content")
        )

        val description = document.selectFirst("div.video-description div.read-more-content")
            ?.ownText()
            ?.trim()
            ?.ifBlank { null }
            ?: document.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val tags = (
            document.select("div.collapsible a.btns, div.collapsible a.btn:not(.expand)") +
                document.select("ul.tags-list a.btn")
            )
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val recommendations = document.select("div#list_videos_related_videos_items div.col")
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
        val response = app.get(data, referer = mainUrl)
        val html = response.text
        val document = response.document
        val addedUrls = mutableSetOf<String>()

        fun emitLink(rawUrl: String, labelHint: String?) {
            val fixedUrl = fixUrlNull(rawUrl) ?: return
            if (fixedUrl.contains("_preview") || fixedUrl.contains("/ads/")) return
            if (!addedUrls.add(fixedUrl)) return

            val qualityLabel = when {
                !labelHint.isNullOrBlank() -> labelHint.trim()
                fixedUrl.contains("1080p", true) -> "1080p"
                fixedUrl.contains("720p", true) -> "720p"
                fixedUrl.contains("480p", true) -> "480p"
                fixedUrl.contains("360p", true) -> "360p"
                else -> "HD"
            }

            val quality = when {
                qualityLabel.contains("1080", true) -> Qualities.P1080.value
                qualityLabel.contains("720", true) || qualityLabel.equals("HD", true) -> Qualities.P720.value
                qualityLabel.contains("480", true) -> Qualities.P480.value
                qualityLabel.contains("360", true) || qualityLabel.equals("Standard", true) -> Qualities.P360.value
                else -> getQualityFromName(qualityLabel)
            }

            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = "${this.name} ($qualityLabel)",
                    url = fixedUrl,
                    referer = data,
                    quality = quality
                )
            )
        }

        document.select("video#pll source, video source").forEach { source ->
            val src = source.attr("src").ifBlank { source.attr("data-src") }
            val title = source.attr("title").ifBlank { source.attr("label") }
            emitLink(src, title)
        }

        val ldJsonUrl = Regex(""""contentUrl"\s*:\s*"([^"]+)"""")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace("\\/", "/")
        if (!ldJsonUrl.isNullOrBlank()) {
            val resHint = Regex(""""height"\s*:\s*"?(\d+)"?""").find(html)?.groupValues?.getOrNull(1)?.let { "${it}p" }
            emitLink(ldJsonUrl, resHint ?: "HD")
        }

        Regex("""https?://[^"'\\\s]+/get_file/[^"'\\\s]+""")
            .findAll(html)
            .forEach { match ->
                val candidate = match.value.replace("\\/", "/")
                if (!candidate.contains("_preview")) {
                    emitLink(candidate, null)
                }
            }

        return addedUrls.isNotEmpty()
    }
}

