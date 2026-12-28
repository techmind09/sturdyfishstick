package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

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

            val avatar = person.selectFirst("div.img img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }?.takeIf { it.isNotBlank() }?.let { fixUrl(it) }

            ActorData(
                actor = Actor(actorName, avatar),
                role = ActorRole.Supporting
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

        val watchIframeSrc = doc.selectFirst("div.dldokan-player-frame iframe")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }?.takeIf { it.isNotBlank() }?.let { fixUrl(it) }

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

        val payloadData = PayloadData(
            watchUrl = watchIframeSrc,
            downloadLinks = downloadLinks
        ).encode()

        val recommendations = doc.select("div.srelacionados article a").mapNotNull { a ->
            val img = a.selectFirst("img")
            val recTitle = img?.attr("alt")?.trim() ?: return@mapNotNull null
            val recPoster = img.attr("data-src").ifBlank { img.attr("src") }
            val href = a.attr("href").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            newMovieSearchResponse(recTitle, fixUrl(href), TvType.Movie) {
                posterUrl = recPoster.takeIf { it.isNotBlank() }?.let { fixUrl(it) }
            }
        }

        val episodes = doc.select("div#seasons ul.episodios li").mapIndexedNotNull { index, li ->
            val epAnchor = li.selectFirst("div.episodiotitle a[href], a[href]") ?: return@mapIndexedNotNull null
            val epHref = epAnchor.attr("href").trim().takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val epTitle = epAnchor.text().trim().ifBlank { "Episode ${index + 1}" }
            val seasonNum = li.closest("div.se-c")?.selectFirst("div.se-q span.se-t")?.text()
                ?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() } ?: 1
            val epNum = li.selectFirst("div.numerando")?.text()
                ?.let { Regex("""(\d+)\s*$""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
                ?: (index + 1)
            val epPoster = li.selectFirst("div.imagen img")?.let { img ->
                img.attr("data-src").ifBlank { img.attr("src") }
            }?.takeIf { it.isNotBlank() }?.let { fixUrl(it) }

            val epPayload = PayloadData(watchUrl = fixUrl(epHref), downloadLinks = downloadLinks).encode()
            newEpisode(epPayload) {
                name = epTitle
                season = seasonNum
                episode = epNum
                posterUrl = epPoster
            }
        }

        val isSeries = episodes.isNotEmpty() ||
            title.contains(Regex("""\bS\d{1,2}\b|Season|Episode|EP\d+""", RegexOption.IGNORE_CASE)) ||
            doc.selectFirst("div#seasons, ul.episodios") != null

        return if (isSeries && episodes.isNotEmpty()) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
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
        val emittedUrls = ConcurrentHashMap.newKeySet<String>()
        val emittedCount = AtomicInteger(0)
        val payload = PayloadData.decode(data)

        val safeCallback: (ExtractorLink) -> Unit = { link ->
            if (link.url.isNotBlank() && emittedUrls.add(link.url)) {
                emittedCount.incrementAndGet()
                callback(link)
            }
        }

        if (payload != null) {
            payload.watchUrl?.let { watchUrl ->
                extractFromWatchUrl(watchUrl, subtitleCallback, safeCallback)
            }
            payload.downloadLinks.forEach { (label, link) ->
                extractFromDownloadLink(label, link, subtitleCallback, safeCallback)
            }
        } else if (data.isNotBlank()) {
            extractFromWatchUrl(data, subtitleCallback, safeCallback)
        }

        return emittedCount.get() > 0
    }

    private suspend fun extractFromWatchUrl(
        watchUrl: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val foundCount = AtomicInteger(0)
        val res = runCatching { app.get(watchUrl, referer = "$mainUrl/") }.getOrNull() ?: return false
        val html = res.text

        Extractor.extractAny(watchUrl, "$mainUrl/", { link ->
            foundCount.incrementAndGet()
            callback(link)
        }, subtitleCallback)

        Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.value.replace("\\/", "/") }
            .distinct()
            .forEach { streamUrl ->
                val quality = if (streamUrl.contains(".m3u8", true)) Qualities.Unknown.value else Qualities.P720.value
                Extractor.emitLink(
                    callback = { link ->
                        foundCount.incrementAndGet()
                        callback(link)
                    },
                    name = "$name Stream",
                    url = streamUrl,
                    referer = watchUrl,
                    quality = quality,
                    isM3u8 = streamUrl.contains(".m3u8", true)
                )
            }

        res.document.select("iframe[src], source[src], video[src]").forEach { el ->
            val src = el.attr("src").trim().takeIf { it.isNotBlank() }?.let { fixUrl(it) } ?: return@forEach
            if (src != watchUrl) {
                val ok = runCatching {
                    loadExtractor(src, watchUrl, subtitleCallback) { link ->
                        foundCount.incrementAndGet()
                        callback(link)
                    }
                }.getOrDefault(false)
                if (ok) foundCount.incrementAndGet()
            }
        }

        return foundCount.get() > 0
    }

    private suspend fun extractFromDownloadLink(
        label: String,
        link: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val isRedirector = link.contains("/links/") || link.contains("mlhbd.sbs/d/") || link.contains("dldokan_play=")
        val resolvedUrl = if (isRedirector) {
            val doc = runCatching { app.get(link, referer = "$mainUrl/").document }.getOrNull()
            doc?.selectFirst(
                "a[href*='drive'], a[href*='gofile'], a[href*='pixeldrain'], a[href*='mega'], " +
                    "a[href*='mediafire'], a[href*='1fichier'], a[href*='streamtape'], a[href*='dood'], " +
                    "a[href*='filemoon'], a[href*='mixdrop'], a[href*='vidoza'], a[href*='buzzheavier'], " +
                    "a[href*='vikingfile'], a[href*='xcloud'], a[href*='dldokan'], a[href*='r2.dev'], " +
                    "a[href*='.mp4'], a[href*='.mkv']"
            )
                ?.attr("abs:href")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { fixUrl(it) }
                ?: link
        } else {
            link
        }

        val qualityTag = detectQualityLabel(label)
        val quality = detectQualityValue(label)
        val emittedCount = AtomicInteger(0)

        runCatching {
            Extractor.extractAny(resolvedUrl, link, { extractorLink ->
                emittedCount.incrementAndGet()
                val taggedName = if (qualityTag.isNotBlank() && !extractorLink.name.contains(qualityTag, true)) {
                    "${extractorLink.name} [$qualityTag]"
                } else {
                    extractorLink.name
                }
                callback(
                    newExtractorLink(
                        source = extractorLink.source,
                        name = taggedName,
                        url = extractorLink.url,
                        type = extractorLink.type
                    ) {
                        this.referer = extractorLink.referer
                        this.quality = if (extractorLink.quality != Qualities.Unknown.value) extractorLink.quality else quality
                        this.headers = extractorLink.headers
                    }
                )
            }, subtitleCallback)
        }
        if (emittedCount.get() > 0) return true

        val extracted = runCatching {
            loadExtractor(resolvedUrl, link, subtitleCallback) { extractorLink ->
                emittedCount.incrementAndGet()
                callback(extractorLink)
            }
        }.getOrDefault(false)

        return emittedCount.get() > 0 || extracted
    }

    private fun detectQualityLabel(label: String): String = when {
        label.contains("2160p", true) || label.contains("4k", true) -> "4K"
        label.contains("1080p", true) -> "1080p"
        label.contains("720p", true) || label.contains("hevc 720p", true) -> "720p"
        label.contains("480p", true) -> "480p"
        else -> ""
    }

    private fun detectQualityValue(label: String): Int = when {
        label.contains("2160p", true) || label.contains("4k", true) -> Qualities.P2160.value
        label.contains("1080p", true) -> Qualities.P1080.value
        label.contains("720p", true) || label.contains("hevc 720p", true) -> Qualities.P720.value
        label.contains("480p", true) -> Qualities.P480.value
        else -> Qualities.Unknown.value
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = selectFirst("div.poster a[href], div.image a[href], h3 a[href], a[href]") ?: return null
        val href = anchor.attr("href").trim().takeIf { it.isNotBlank() }?.let { fixUrl(it) } ?: return null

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
            val obj = JSONObject()
            if (!watchUrl.isNullOrBlank()) obj.put("w", watchUrl)
            val arr = JSONArray()
            downloadLinks.forEach { (label, href) ->
                arr.put(JSONArray().put(label).put(href))
            }
            obj.put("l", arr)
            return "MLHBD_JSON::${obj}"
        }

        companion object {
            fun decode(raw: String): PayloadData? {
                if (!raw.startsWith("MLHBD_JSON::")) return null
                return runCatching {
                    val obj = JSONObject(raw.removePrefix("MLHBD_JSON::"))
                    val watch = obj.optString("w").takeIf { it.isNotBlank() }
                    val arr = obj.optJSONArray("l") ?: JSONArray()
                    val links = buildList {
                        for (i in 0 until arr.length()) {
                            val pair = arr.optJSONArray(i) ?: continue
                            val label = pair.optString(0)
                            val href = pair.optString(1)
                            if (label.isNotBlank() && href.isNotBlank()) add(label to href)
                        }
                    }
                    PayloadData(watch, links)
                }.getOrNull()
            }
        }
    }
}

