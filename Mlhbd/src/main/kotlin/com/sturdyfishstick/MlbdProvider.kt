package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import java.net.URLDecoder
import java.net.URLEncoder
import org.jsoup.nodes.Element

class MlbdProvider : MainAPI() {
    override var mainUrl = "https://mlhbd.xyz"
    override var name = "MLHBD"
    override val hasMainPage = true
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.AsianDrama,
        TvType.NSFW
    )

    override val mainPage = mainPageOf(
        "$mainUrl/" to "Latest Movies",
        "$mainUrl/movies/" to "All Movies",
        "$mainUrl/genre/ullu-orginal/" to "Ullu Originals",
        "$mainUrl/genre/18-adult/" to "18+ Adult",
        "$mainUrl/genre/bangla/" to "Bangla",
        "$mainUrl/genre/hindi/" to "Hindi",
        "$mainUrl/genre/filipino/" to "Filipino",
        "$mainUrl/genre/english/" to "English"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            val base = request.data.trimEnd('/')
            "$base/page/$page/"
        }

        val doc = app.get(url).document
        val items = doc.select("div.module div.content div.items.normal article.item, article.item").mapNotNull {
            it.toSearchResult()
        }.distinctBy { it.url }

        return newHomePageResponse(
            list = listOf(HomePageList(request.name, items)),
            hasNext = doc.selectFirst("div.pagination a.next, a.nextpostslink, a.page-numbers.next") != null
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$mainUrl/?s=$encoded"
        val doc = app.get(url).document
        return doc.select("article.item, div.result-item article, div.search-page article").mapNotNull {
            it.toSearchResult()
        }.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url).document

        val title = doc.selectFirst("div.sheader div.data h1, div.filmsoo-dl-movie-title h2, h1.entry-title")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" - ")?.trim()
            ?: "Unknown"

        val poster = doc.selectFirst("div.sheader div.poster img, img.custom-logo")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        } ?: doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()

        val year = doc.selectFirst("div.sheader div.extra span.date")?.text()?.let { text ->
            Regex("""\b(19|20)\d{2}\b""").find(text)?.value?.toIntOrNull()
        }

        val duration = doc.selectFirst("div.sheader div.extra span.runtime")?.text()?.let { text ->
            Regex("""\d+""").find(text)?.value?.toIntOrNull()
        }

        val tags = doc.select("div.sheader div.sgeneros a").map { it.text().trim() }
            .filter { it.isNotBlank() }

        val castActors = doc.select("div#cast div.persons div.person[itemprop=actor]").mapNotNull { person ->
            val actorName = person.selectFirst("div.data div.name a, meta[itemprop=name]")
                ?.let { if (it.hasAttr("content")) it.attr("content") else it.text() }
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            val role = person.selectFirst("div.data div.caracter")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val avatar = person.selectFirst("div.img img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }?.takeIf { it.isNotBlank() }?.let { fixUrl(it) }

            ActorData(
                actor = Actor(actorName, avatar),
                role = role
            )
        }

        val directorName = doc.selectFirst("div#cast div.person[itemprop=director] div.data div.name a")?.text()?.trim()

        val plot = buildString {
            val own = doc.selectFirst("div#info div.wp-content")?.ownText()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()
            if (!own.isNullOrBlank()) append(own)
            if (!directorName.isNullOrBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("Director: $directorName")
            }
        }.takeIf { it.isNotBlank() }

        val isSeries = title.contains(Regex("""\bS\d{1,2}\b|Season|Episode|EP\d+""", RegexOption.IGNORE_CASE)) ||
            doc.selectFirst("div#seasons, ul.episodios") != null

        val watchIframeSrc = doc.selectFirst("div.dldokan-player-frame iframe")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }?.let { fixUrl(it) }

        val dooplayDownloadLinks = doc.select("div#download a[href]").mapNotNull { anchor ->
            val href = anchor.attr("href").trim()
            if (href.isBlank() || href.startsWith("javascript:")) return@mapNotNull null

            val container = anchor.closest("td.download-action") ?: anchor.parent()
            val lang = container?.selectFirst(".meta-tags .lan")?.text()?.trim().orEmpty()
            val quality = container?.selectFirst(".meta-tags .qua")?.text()?.trim().orEmpty()
            val size = container?.selectFirst(".meta-tags .siz")?.text()?.trim().orEmpty()
            val btnText = anchor.text().trim().ifBlank { "Download" }

            val label = listOf(btnText, lang, quality, size)
                .filter { it.isNotBlank() }
                .joinToString(" ")

            label to fixUrl(href)
        }

        val filmsooDownloadLinks = doc.select("div.filmsoo-dl-panel div.filmsoo-dl-item").mapNotNull { item ->
            val anchor = item.selectFirst("a.filmsoo-dl-action[href], a[href]") ?: return@mapNotNull null
            val href = anchor.attr("href").trim()
            if (href.isBlank() || href.startsWith("javascript:")) return@mapNotNull null

            val quality = item.selectFirst("div.filmsoo-dl-quality")?.text()?.trim().orEmpty()
            val actionText = anchor.selectFirst(".filmsoo-dl-action-text")?.text()?.trim()
                ?: anchor.text().trim().ifBlank { "Download" }

            val label = listOf(actionText, quality)
                .filter { it.isNotBlank() }
                .joinToString(" ")

            label to fixUrl(href)
        }

        val downloadLinks = (dooplayDownloadLinks + filmsooDownloadLinks).distinctBy { it.second }

        val payload = PayloadData(
            watchUrl = watchIframeSrc,
            downloadLinks = downloadLinks
        )
        val payloadData = payload.encode()

        val recommendations = doc.select("div.srelacionados article a").mapNotNull { a ->
            val img = a.selectFirst("img")
            val recTitle = img?.attr("alt")?.trim() ?: return@mapNotNull null
            val recPoster = img.attr("data-src").ifBlank { img.attr("src") }
            newMovieSearchResponse(recTitle, fixUrl(a.attr("href")), TvType.Movie) {
                posterUrl = recPoster.takeIf { it.isNotBlank() }?.let { fixUrl(it) }
            }
        }

        return if (isSeries) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, emptyList()) {
                posterUrl = poster?.let { fixUrl(it) }
                this.year = year
                this.plot = plot
                this.tags = tags
                this.duration = duration
                this.actors = castActors
                this.recommendations = recommendations
            }
        } else {
            newMovieLoadResponse(title, url, TvType.Movie, payloadData) {
                posterUrl = poster?.let { fixUrl(it) }
                this.year = year
                this.plot = plot
                this.tags = tags
                this.duration = duration
                this.actors = castActors
                this.recommendations = recommendations
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var emitted = false

        val payload = PayloadData.decode(data)

        if (payload != null) {
            payload.watchUrl?.let { watchUrl ->
                if (extractFromWatchUrl(watchUrl, callback)) emitted = true
            }

            payload.downloadLinks.forEach { (label, link) ->
                if (extractFromDownloadLink(label, link, callback)) emitted = true
            }
        } else if (data.isNotBlank()) {
            if (extractFromWatchUrl(data, callback)) emitted = true
        }

        return emitted
    }

    private suspend fun extractFromWatchUrl(
        watchUrl: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        val res = app.get(watchUrl, referer = "$mainUrl/")
        val html = res.text

        Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.value.replace("\\/", "/") }
            .distinct()
            .forEach { streamUrl ->
                found = true
                val quality = if (streamUrl.contains(".m3u8", true)) Qualities.Unknown.value else Qualities.P720.value
                callback(
                    newExtractorLink(
                        source = name,
                        name = "$name Stream",
                        url = streamUrl,
                        type = if (streamUrl.contains(".m3u8", true)) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                    ) {
                        this.referer = watchUrl
                        this.quality = quality
                    }
                )
            }

        res.document.select("iframe[src], source[src], video[src]").forEach { el ->
            val src = fixUrl(el.attr("src"))
            if (src.isNotBlank() && src != watchUrl) {
                found = true
                loadExtractor(src, watchUrl, {}, callback)
            }
        }

        return found
    }

    private suspend fun extractFromDownloadLink(
        label: String,
        link: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val isRedirector = link.contains("/links/") || link.contains("mlhbd.sbs/d/")
        val resolvedUrl = if (isRedirector) {
            val doc = runCatching { app.get(link, referer = "$mainUrl/").document }.getOrNull()
            doc?.selectFirst("a[href*='drive'], a[href*='gofile'], a[href*='pixeldrain'], a[href*='mega'], a[href*='mediafire'], a[href*='1fichier'], a[href*='streamtape'], a[href*='dood'], a[href*='filemoon'], a[href*='mixdrop'], a[href*='vidoza'], a[href*='.mp4'], a[href*='.mkv']")
                ?.attr("href")
                ?.let { fixUrl(it) }
                ?: link
        } else {
            link
        }

        val quality = when {
            label.contains("2160p", true) || label.contains("4k", true) -> Qualities.P2160.value
            label.contains("1080p", true) -> Qualities.P1080.value
            label.contains("720p", true) || label.contains("hevc 720p", true) -> Qualities.P720.value
            label.contains("480p", true) -> Qualities.P480.value
            else -> Qualities.Unknown.value
        }

        if (resolvedUrl.matches(Regex(""".*\.(mp4|mkv|webm|avi)(\?.*)?$""", RegexOption.IGNORE_CASE))) {
            callback(
                newExtractorLink(
                    source = name,
                    name = "$name - $label",
                    url = resolvedUrl,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = link
                    this.quality = quality
                }
            )
            return true
        }

        val extracted = runCatching {
            loadExtractor(resolvedUrl, link, {}, callback)
        }.getOrDefault(false)

        if (!extracted) {
            callback(
                newExtractorLink(
                    source = name,
                    name = "$name - $label",
                    url = resolvedUrl,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = mainUrl
                    this.quality = quality
                }
            )
        }

        return true
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = selectFirst("div.poster a[href], div.image a[href], h3 a[href], a[href]") ?: return null
        val href = fixUrl(anchor.attr("href"))
        if (href.isBlank()) return null

        val img = selectFirst("img")
        val title = selectFirst("div.data h3 a, h3.title, div.data h3, img")?.let { el ->
            if (el.tagName() == "img") el.attr("alt") else el.text()
        }?.trim().orEmpty()
        if (title.isBlank()) return null

        val poster = img?.let { it.attr("data-src").ifBlank { it.attr("src") } }
            ?.takeIf { it.isNotBlank() }
            ?.let { fixUrl(it) }

        val typeText = selectFirst("span.ttype2, span.item_type")?.text()?.trim().orEmpty()
        val isSeries = hasClass("tvshows") ||
            typeText.contains("Series", true) ||
            href.contains("/tvshows/")

        return if (isSeries) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                posterUrl = poster
            }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) {
                posterUrl = poster
            }
        }
    }

    private data class PayloadData(
        val watchUrl: String? = null,
        val downloadLinks: List<Pair<String, String>> = emptyList()
    ) {
        fun encode(): String {
            val w = URLEncoder.encode(watchUrl.orEmpty(), "UTF-8")
            val links = downloadLinks.joinToString(";") { (label, href) ->
                "${URLEncoder.encode(label, "UTF-8")}|${URLEncoder.encode(href, "UTF-8")}"
            }
            return "MLHBD_PAYLOAD::$w::$links"
        }

        companion object {
            fun decode(raw: String): PayloadData? {
                if (!raw.startsWith("MLHBD_PAYLOAD::")) return null
                val parts = raw.removePrefix("MLHBD_PAYLOAD::").split("::", limit = 2)
                val watch = parts.getOrNull(0)?.takeIf { it.isNotBlank() }
                    ?.let { URLDecoder.decode(it, "UTF-8") }
                val links = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?.split(";")
                    ?.mapNotNull { entry ->
                        val pair = entry.split("|", limit = 2)
                        val label = pair.getOrNull(0)?.let { URLDecoder.decode(it, "UTF-8") }
                        val href = pair.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") }
                        if (label != null && href != null) label to href else null
                    }.orEmpty()
                return PayloadData(watch, links)
            }
        }
    }
}

