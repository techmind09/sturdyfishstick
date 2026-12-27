package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class RetroTubeProvider : MainAPI() {
    override var mainUrl = "https://sexvideos.fit"
    override var name = "RetroTube"
    override val hasMainPage = true
    override var lang = "en"
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/?filter=latest" to "Latest Videos",
        "$mainUrl/?filter=longest" to "Longest Videos",
        "$mainUrl/?filter=random" to "Random Videos",
        "$mainUrl/category/indian-sex-videos/" to "Indian Sex Videos",
        "$mainUrl/category/indian-porn-videos/" to "Indian Porn Videos",
        "$mainUrl/category/viral-sex-video/" to "Viral Sex Video",
        "$mainUrl/category/hindi-blue-film/" to "Hindi Blue Film",
        "$mainUrl/category/telegram-viral-sex/" to "Telegram Viral Sex",
        "$mainUrl/category/sex-videos/" to "Sex Videos",
        "$mainUrl/category/sex-video/" to "Sex Video"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            val base = request.data.substringBefore("?").trimEnd('/')
            val query = request.data.substringAfter("?", "")
            if (query.isNotEmpty()) "$base/page/$page/?$query" else "$base/page/$page/"
        }

        val doc = app.get(url).document
        val items = doc.select("#main .videos-list article.loop-video")
            .mapNotNull { it.toSearchResult() }

        val homePageList = mutableListOf(
            HomePageList(request.name, items)
        )

        // On page 1 of the first tab, automatically fetch any extra categories from /categories/
        if (page == 1 && request.name == "Latest Videos") {
            val existingUrls = mainPage.map { it.data.trimEnd('/') }.toSet()
            runCatching {
                val catDoc = app.get("$mainUrl/categories/").document
                catDoc.select(".categories-list article.thumb-block a[href], a[href*='/category/']")
                    .mapNotNull { a ->
                        val catUrl = fixUrlNull(a.attr("href"))?.trimEnd('/') ?: return@mapNotNull null
                        if (catUrl in existingUrls) return@mapNotNull null
                        val catTitle = a.selectFirst(".cat-title")?.text()?.trim()
                            ?: a.attr("title").trim().ifBlank { a.text().trim() }
                        if (catTitle.isBlank()) return@mapNotNull null
                        catTitle to "$catUrl/"
                    }
                    .distinctBy { it.second }
                    .forEach { (catTitle, catUrl) ->
                        val subDoc = app.get(catUrl).document
                        val subItems = subDoc.select("#main .videos-list article.loop-video")
                            .mapNotNull { it.toSearchResult() }
                        if (subItems.isNotEmpty()) {
                            homePageList.add(HomePageList(catTitle, subItems))
                        }
                    }
            }
        }

        return newHomePageResponse(homePageList, hasNext = items.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val doc = app.get("$mainUrl/?s=$encoded").document
        return doc.select("#main .videos-list article.loop-video")
            .mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url).document
        val title = doc.selectFirst("h1.entry-title, meta[property=og:title]")
            ?.let { if (it.hasAttr("content")) it.attr("content") else it.text() }
            ?.trim()
            ?: "Untitled"

        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?: doc.selectFirst("video")?.attr("poster")

        val plot = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val tags = doc.select("a[rel=tag], .tags-list a, .cat-links a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val recommendations = doc.select("#sidebar .videos-list article.loop-video, .related-videos article.loop-video")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            posterUrl = fixUrlNull(poster)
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
        val doc = app.get(data).document
        var found = false

        doc.select("video source[src], video[src]").forEach { el ->
            val src = fixUrlNull(el.attr("src")) ?: return@forEach
            val quality = el.attr("label").ifBlank { el.attr("res") }.let(::getQualityFromName)
            callback(
                newExtractorLink(
                    source = name,
                    name = name,
                    url = src,
                    type = if (src.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                ) {
                    referer = data
                    this.quality = quality
                }
            )
            found = true
        }

        doc.select("iframe[src]").forEach { iframe ->
            val embedUrl = fixUrlNull(iframe.attr("src")) ?: return@forEach
            if (loadExtractor(embedUrl, data, subtitleCallback, callback)) {
                found = true
            }
        }

        return found
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val link = selectFirst("a[href]") ?: return null
        val href = fixUrlNull(link.attr("href")) ?: return null
        val title = selectFirst(".entry-header span")?.text()?.trim()
            ?: link.attr("title").trim()
        if (title.isEmpty()) return null

        val poster = attr("data-main-thumb").ifBlank {
            selectFirst("img")?.attr("src").orEmpty()
        }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            posterUrl = fixUrlNull(poster)
        }
    }
}
