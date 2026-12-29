package com.sturdyfishstick

import com.lagradost.api.Log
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
        TvType.AnimeMovie,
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
        Log.d("MLHBD_DEBUG", "load() url=$url watch=$watchIframeSrc downloads=${downloadLinks.size}")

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

        Log.d("MLHBD_DEBUG", "loadLinks watch=${payload?.watchUrl} downloads=${payload?.downloadLinks?.size}")

        suspend fun emitExtractorLink(link: ExtractorLink, qualityTag: String) {
            if (link.url.isNotBlank() && emittedUrls.add(link.url)) {
                val displayName = if (qualityTag.isNotBlank() && !link.name.contains(qualityTag, true)) {
                    "${link.name} [$qualityTag]"
                } else {
                    link.name
                }
                emittedCount.incrementAndGet()
                callback(
                    newExtractorLink(
                        source = link.source,
                        name = displayName,
                        url = link.url,
                        type = link.type
                    ) {
                        this.referer = link.referer
                        this.quality = link.quality
                        this.headers = link.headers
                    }
                )
            }
        }

        if (payload != null) {
            payload.watchUrl?.let { watchUrl ->
                val collected = mutableListOf<ExtractorLink>()
                extractExtractorSources(watchUrl, "$mainUrl/", subtitleCallback) { collected.add(it) }
                collected.forEach { emitExtractorLink(it, "") }
            }
            payload.downloadLinks.amap { (label, link) ->
                val resolvedUrl = resolveInnerExtractorUrl(link)
                val qualityTag = detectQualityLabel(label)
                val collected = mutableListOf<ExtractorLink>()
                extractExtractorSources(resolvedUrl, link, subtitleCallback) { collected.add(it) }
                collected.forEach { emitExtractorLink(it, qualityTag) }
            }
        } else if (data.isNotBlank()) {
            val collected = mutableListOf<ExtractorLink>()
            extractExtractorSources(data, "$mainUrl/", subtitleCallback) { collected.add(it) }
            collected.forEach { emitExtractorLink(it, "") }
        }

        Log.d("MLHBD_DEBUG", "loadLinks done emitted=${emittedCount.get()}")
        return emittedCount.get() > 0
    }

    private suspend fun extractExtractorSources(
        targetUrl: String,
        referer: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        onLink: (ExtractorLink) -> Unit
    ) {
        Log.d("MLHBD_DEBUG", "Extracting: $targetUrl (ref=$referer)")
        runCatching {
            Extractor.extractAny(
                url = targetUrl,
                referer = referer,
                callback = { link ->
                    Log.d("MLHBD_DEBUG", "Found link: ${link.name} -> ${link.url}")
                    onLink(link)
                },
                subtitleCallback = subtitleCallback
            )
        }.onFailure { e ->
            Log.e("MLHBD_DEBUG", "Extractor failed for $targetUrl: ${e.message}")
        }
    }

    private suspend fun resolveInnerExtractorUrl(link: String): String {
        val isRedirector = link.contains("/links/") || link.contains("mlhbd.sbs/d/") || link.contains("dldokan_play=")
        if (!isRedirector) return link

        val doc = runCatching { app.get(link, referer = "$mainUrl/").document }
            .onFailure { Log.e("MLHBD_DEBUG", "Redirector fetch failed: $link -> ${it.message}") }
            .getOrNull() ?: return link

        val found = doc.selectFirst(
            "a[href*='gofile'], a[href*='pixeldrain'], a[href*='xcloud'], a[href*='buzzheavier'], " +
                "a[href*='vikingfile'], a[href*='dldokan'], a[href*='filepress'], a[href*='filebee'], " +
                "a[href*='multicloud'], a[href*='gdxfiles'], a[href*='gdflix'], a[href*='hubcloud'], " +
                "a[href*='shikshakdaak'], a[href*='filesdl'], " +
                "a[href*='r2.dev'], a[href*='r2.cloudflarestorage.com']"
        )
            ?.attr("abs:href")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { fixUrl(it) }

        Log.d("MLHBD_DEBUG", "Resolved redirector: $link -> ${found ?: "NOT FOUND"}")
        return found ?: link
    }

    private fun detectQualityLabel(label: String): String = when {
        label.contains("2160p", true) || label.contains("4k", true) -> "4K"
        label.contains("1080p", true) -> "1080p"
        label.contains("720p", true) || label.contains("hevc 720p", true) -> "720p"
        label.contains("480p", true) -> "480p"
        else -> ""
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

