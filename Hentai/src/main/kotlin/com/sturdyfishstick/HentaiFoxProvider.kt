package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

class HentaiFoxProvider : MainAPI() {
    override var mainUrl = "https://hentaifox.tv"
    override var name = "HentaiFox"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    private val requestHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/"
        )

    override val mainPage = mainPageOf(
        "$mainUrl/" to "Recent Upload",
        "$mainUrl/random/" to "Random",
        "$mainUrl/series/" to "Series",
        "$mainUrl/tags/" to "Tags"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            val sep = if (request.data.contains("?")) "&" else "?"
            "${request.data}${sep}page=$page"
        }

        val response = app.get(url, headers = requestHeaders)
        val doc = response.document

        val isRandom = request.data.contains("/random/", ignoreCase = true)
        val isTags = request.data.contains("/tags/", ignoreCase = true)
        val isSeries = request.data.contains("/series/", ignoreCase = true)

        val videoItems = doc.select("div.sub_overview a.a_item").mapNotNull { it.toSearchResult() }

        val items = when {
            isRandom -> {
                val picked = doc.extractSingleVideoCard(response.url)
                (listOfNotNull(picked) + videoItems).distinctBy { it.url }
            }
            isTags -> {
                videoItems.ifEmpty { doc.extractDirectoryItems("tags") }
            }
            isSeries -> {
                videoItems.ifEmpty { doc.extractDirectoryItems("series") }
            }
            else -> videoItems
        }

        val hasNext = doc.select("ul.pagination li.page-item:not(.disabled) a.page-link")
            .any { it.text().trim().equals("Next", ignoreCase = true) }

        return newHomePageResponse(
            list = listOf(HomePageList(request.name, items)),
            hasNext = hasNext
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val rawHref = attr("href").trim()
        if (rawHref.isBlank() || !rawHref.contains("/video/", ignoreCase = true)) return null

        val title = selectFirst("div.video_title")?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: return null

        val href = fixUrl(rawHref)
        val posterUrl = fixUrlNull(selectFirst("div.video_cover img")?.extractImageUrl())

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = requestHeaders
        }
    }

    private fun Document.extractSingleVideoCard(pageUrl: String): SearchResponse? {
        if (!pageUrl.contains("/video/", ignoreCase = true)) return null

        val title = selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore(" | HentaiFox")
            ?.substringBefore(" - HentaiFox")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: return null

        val rawPoster = selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: selectFirst("video")?.attr("poster")?.trim()?.takeIf { it.isNotBlank() }
            ?: selectFirst("div.video_cover img")?.extractImageUrl()

        return newMovieSearchResponse(title, pageUrl, TvType.NSFW) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = requestHeaders
        }
    }

    private fun Document.extractDirectoryItems(kind: String): List<SearchResponse> {
        val selector = if (kind == "tags") {
            "a[href*=/tag/], a[href*=/tags/]"
        } else {
            "a[href*=/series/]"
        }

        return select(selector)
            .filterNot { it.isNavOrFooter() }
            .mapNotNull { el ->
                val rawHref = el.attr("href").trim()
                if (rawHref.isBlank() || rawHref.startsWith("#")) return@mapNotNull null

                val href = fixUrl(rawHref)
                if (!href.startsWith(mainUrl, ignoreCase = true)) return@mapNotNull null
                if (href.contains("?page=", ignoreCase = true)) return@mapNotNull null

                val cleanPath = href
                    .substringAfter("://")
                    .substringAfter("/", "")
                    .substringBefore("?")
                    .substringBefore("#")
                    .trim('/')
                    .lowercase()

                if (cleanPath.isBlank() || cleanPath == "tag" || cleanPath == "tags" || cleanPath == "series") {
                    return@mapNotNull null
                }

                val title = el.selectFirst("div.video_title, .tag_name, .series_title, span.name, h2, h3")
                    ?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: el.text().trim().takeIf { it.isNotBlank() }
                    ?: el.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null

                val poster = fixUrlNull(el.selectFirst("img")?.extractImageUrl())

                newTvSeriesSearchResponse(title, href, TvType.NSFW) {
                    this.posterUrl = poster
                    this.posterHeaders = requestHeaders
                }
            }
            .distinctBy { it.url }
    }

    private fun Element.isNavOrFooter(): Boolean {
        val blockedClasses = setOf("navbar", "footer", "pagination", "sort_area", "offsite")
        val blockedIds = setOf("dropdown_menu", "age-limit-modal")
        return parents().any { parent ->
            parent.id() in blockedIds || parent.classNames().any { it in blockedClasses }
        }
    }

    private fun Element.extractImageUrl(): String? {
        return listOf(
            attr("data-src"),
            attr("data-original"),
            attr("src")
        ).firstOrNull { value ->
            value.isNotBlank() && !value.trim().startsWith("data:", ignoreCase = true)
        }?.trim()
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$mainUrl/search/?q=$encoded"
        val doc = app.get(url, headers = requestHeaders).document
        return doc.select("div.sub_overview a.a_item").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val fixedUrl = fixUrl(url)
        val doc = app.get(fixedUrl, headers = requestHeaders).document

        val isCollectionUrl = fixedUrl.contains("/tag/", ignoreCase = true) ||
            fixedUrl.contains("/tags/", ignoreCase = true) ||
            fixedUrl.contains("/series/", ignoreCase = true)

        if (isCollectionUrl) {
            return loadCollection(fixedUrl, doc)
        }

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore(" | HentaiFox")
            ?.substringBefore(" - HentaiFox")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.trim()
            ?: return null

        val rawPoster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("video")?.attr("poster")?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("div.video_cover img")?.extractImageUrl()

        val description = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val tags = doc.select("a[href*=/tag/], a[href*=/tags/]")
            .filterNot { it.isNavOrFooter() }
            .map { it.text().trim() }
            .filter { it.isNotBlank() && !it.equals("Tags", ignoreCase = true) }
            .distinct()

        val recommendations = doc.select("div.sub_overview a.a_item")
            .mapNotNull { it.toSearchResult() }
            .filter { it.url != fixedUrl }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, fixedUrl, TvType.NSFW, fixedUrl) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = requestHeaders
            this.plot = description
            if (tags.isNotEmpty()) this.tags = tags
            if (recommendations.isNotEmpty()) this.recommendations = recommendations
        }
    }

    private suspend fun loadCollection(fixedUrl: String, doc: Document): LoadResponse? {
        val videoElements = doc.select("div.sub_overview a.a_item")
            .filter { it.attr("href").contains("/video/", ignoreCase = true) }
            .distinctBy { fixUrl(it.attr("href").trim()) }

        val episodes = videoElements.mapIndexedNotNull { index, el ->
            val rawHref = el.attr("href").trim()
            if (rawHref.isBlank()) return@mapIndexedNotNull null

            val epUrl = fixUrl(rawHref)
            val epTitle = el.selectFirst("div.video_title")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: "Episode ${index + 1}"
            val epPoster = fixUrlNull(el.selectFirst("div.video_cover img")?.extractImageUrl())

            newEpisode(epUrl) {
                this.name = epTitle
                this.posterUrl = epPoster
                this.episode = index + 1
            }
        }

        if (episodes.isEmpty()) return null

        val rawTitle = doc.selectFirst("h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.substringBefore(" | HentaiFox")
                ?.substringBefore(" - HentaiFox")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: fixedUrl.trimEnd('/').substringAfterLast('/')
                .replace('-', ' ')
                .replaceFirstChar { it.uppercase() }

        val poster = fixUrlNull(
            doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                ?.takeIf { it.isNotBlank() }
        ) ?: episodes.firstOrNull()?.posterUrl

        return newTvSeriesLoadResponse(rawTitle, fixedUrl, TvType.NSFW, episodes) {
            this.posterUrl = poster
            this.posterHeaders = requestHeaders
            this.plot = doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val fixedUrl = fixUrl(data)
        val response = app.get(fixedUrl, headers = requestHeaders)
        val doc = response.document
        val normalizedHtml = response.text.replace("\\/", "/")

        var found = false
        val seenUrls = mutableSetOf<String>()

        suspend fun emitDirectLink(rawUrl: String, label: String) {
            val linkUrl = fixUrlNull(rawUrl.trim()) ?: return
            if (!linkUrl.startsWith("http", ignoreCase = true)) return
            if (!seenUrls.add(linkUrl)) return

            val isM3u8 = linkUrl.contains(".m3u8", ignoreCase = true)
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = if (label.isNotBlank()) "$name - $label" else name,
                    url = linkUrl,
                    type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = parseQuality(label.ifBlank { linkUrl })
                    this.headers = requestHeaders
                }
            )
            found = true
        }

        // 1) Direct <video> / <source> tags
        doc.select("video source, video[src]").forEach { el ->
            val src = el.attr("src").ifBlank { el.attr("data-src") }
            if (src.isNotBlank()) {
                val label = el.attr("label").ifBlank { el.attr("size") }.ifBlank { el.attr("res") }
                emitDirectLink(src, label)
            }
        }

        // 2) Embedded iframes
        doc.select("iframe[src], iframe[data-src]").forEach { iframe ->
            val iframeSrc = iframe.attr("src").ifBlank { iframe.attr("data-src") }
            val fixedIframe = fixUrlNull(iframeSrc) ?: return@forEach
            val lower = fixedIframe.lowercase()
            if (lower.contains("recaptcha") || lower.contains("google.com") ||
                lower.contains("disqus") || lower.contains("hentaigold")
            ) {
                return@forEach
            }
            if (seenUrls.add(fixedIframe)) {
                if (loadExtractor(fixedIframe, "$mainUrl/", subtitleCallback, callback)) {
                    found = true
                }
            }
        }

        // 3) Inline script regex fallback (.m3u8 / .mp4)
        val mediaRegex = Regex(
            """https?://[^"'\s<>]+?\.(?:m3u8|mp4)(?:\?[^"'\s<>]*)?""",
            RegexOption.IGNORE_CASE
        )
        mediaRegex.findAll(normalizedHtml).forEach { match ->
            emitDirectLink(match.value, "")
        }

        return found
    }

    private fun parseQuality(label: String): Int {
        return when {
            label.contains("2160") || label.contains("4k", ignoreCase = true) -> Qualities.P2160.value
            label.contains("1440") -> Qualities.P1440.value
            label.contains("1080") -> Qualities.P1080.value
            label.contains("720") -> Qualities.P720.value
            label.contains("480") -> Qualities.P480.value
            label.contains("360") -> Qualities.P360.value
            else -> Qualities.Unknown.value
        }
    }
}

