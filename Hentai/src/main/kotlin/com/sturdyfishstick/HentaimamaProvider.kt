package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class HentaimamaProvider : MainAPI() {
    override var mainUrl = "https://hentaimama.io"
    override var name = "Hentaimama"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override var lang = "en"
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")
        private val NUMBER_REGEX = Regex("""(\d+)""")
        private val RATING_REGEX = Regex("""(\d+(?:\.\d+)?)""")
        private val EP_SUFFIX_REGEX =
            Regex("""\s*[-–—]\s*(?:Episode|Ep\.?)\s*\d+.*$""", RegexOption.IGNORE_CASE)
        private val TITLE_EP_REGEX =
            Regex("""(?:Episode|Ep\.?)\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val NONCE_REGEX =
            Regex("""dtGonza\s*=\s*\{[^}]*["']nonce["']\s*:\s*["']([^"']+)["']""")
        private val AJAX_URL_REGEX =
            Regex("""["'](https?://[^"']*admin-ajax\.php)["']""")
        private val POST_ID_JS_REGEX =
            Regex("""\ba\s*:\s*['"](\d+)['"]""")
        private val POST_ID_BODY_REGEX =
            Regex("""postid-(\d+)""")
        private val POST_ID_SHORTLINK_REGEX =
            Regex("""[?&]p=(\d+)""")
        private val POST_ID_CACHE_REGEX =
            Regex("""["'](?:postId|episode)["']\s*:\s*["']?(\d+)["']?""")
        private val PART_OF_SERIES_URL_REGEX =
            Regex("""["']partOfSeries["']\s*:\s*\{[^}]*["']url["']\s*:\s*["']([^"']+)["']""")
        private val OPTION_ID_REGEX =
            Regex("""option-(\d+)""", RegexOption.IGNORE_CASE)

        private val SOURCE_OBJ_REGEX = Regex(
            """\{[^{}]*(?:file|src|url)["']?\s*[:=]\s*["'](https?://[^"']+\.(?:m3u8|mp4)(?:\?[^"']*)?)["'][^{}]*\}""",
            RegexOption.IGNORE_CASE
        )
        private val MEDIA_KV_REGEX = Regex(
            """(?:file|src|url|hls|mp4|source)["']?\s*[:=]\s*["'](https?://[^"']+\.(?:m3u8|mp4)(?:\?[^"']*)?)["']""",
            RegexOption.IGNORE_CASE
        )
        private val RAW_MEDIA_REGEX = Regex(
            """https?://[^"'\s<>\\]+\.(?:m3u8|mp4)(?:\?[^"'\s<>\\]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val LABEL_KV_REGEX = Regex(
            """["']?(?:label|size|res|quality|title)["']?\s*[:=]\s*["']?([0-9]{3,4}p?|4K|HD|SD|FHD)["']?""",
            RegexOption.IGNORE_CASE
        )
        private val SUB_OBJ_REGEX = Regex(
            """\{[^{}]*(?:file|src|url)["']?\s*[:=]\s*["'](https?://[^"']+\.(?:vtt|srt)(?:\?[^"']*)?)["'][^{}]*\}""",
            RegexOption.IGNORE_CASE
        )
        private val SUB_RAW_REGEX = Regex(
            """https?://[^"'\s<>\\]+\.(?:vtt|srt)(?:\?[^"'\s<>\\]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val SUB_LANG_REGEX = Regex(
            """["']?(?:label|srclang|lang|language)["']?\s*[:=]\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )

        private val AD_KEYWORDS = listOf(
            "juicyads", "magsrv", "sadbaguette", "aivanta", "renamereptiliantrance",
            "doubleclick", "googlesyndication", "cloudflareinsights", "turnstile",
            "ad-provider", "hentaihub.com/go/", "/wp-content/uploads/"
        )

        private val JUNK_MEDIA_KEYWORDS = listOf(
            "loading.gif", "preview", "snapshot", "trailer", "banner", ".jpg", ".jpeg", ".png", ".webp"
        )
    }

    private val baseHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to DEFAULT_USER_AGENT,
            "Accept-Language" to "en-US,en;q=0.9"
        )

    @Volatile
    private var cachedNonce: String? = null

    override val mainPage = mainPageOf(
        "$mainUrl/wp-admin/admin-ajax.php?action=dt_rat&tab=monthly" to "Monthly",
        "$mainUrl/wp-admin/admin-ajax.php?action=dt_rat&tab=3d" to "3D",
        "$mainUrl/wp-admin/admin-ajax.php?action=dt_rat&tab=uncensored" to "Uncensored",
        "$mainUrl/recent-episodes/" to "Recently Added",
        "$mainUrl/hentai-series/" to "All Series",
        "$mainUrl/genre/action/" to "Action",
        "$mainUrl/genre/adventure/" to "Adventure",
        "$mainUrl/genre/comedy/" to "Comedy",
        "$mainUrl/genre/drama/" to "Drama",
        "$mainUrl/genre/dubbed/" to "Dubbed",
        "$mainUrl/genre/ecchi/" to "Ecchi",
        "$mainUrl/genre/fantasy/" to "Fantasy",
        "$mainUrl/genre/harem/" to "Harem",
        "$mainUrl/genre/historical/" to "Historical",
        "$mainUrl/genre/horror/" to "Horror",
        "$mainUrl/genre/romance/" to "Romance",
        "$mainUrl/genre/sci-fi/" to "Sci-Fi",
        "$mainUrl/genre/sports/" to "Sports",
        "$mainUrl/genre/supernatural/" to "Supernatural",
        "$mainUrl/genre/vanilla/" to "Vanilla",
        "$mainUrl/genre/yuri/" to "Yuri"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val dataUrl = request.data

        // 1. Homepage AJAX tabs (monthly / 3d / uncensored)
        if (dataUrl.contains("action=dt_rat")) {
            val ajaxUrl = "$dataUrl&page=$page&per=18"
            val headers = baseHeaders + mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to "$mainUrl/"
            )
            val parsed = try {
                val raw = app.get(ajaxUrl, headers = headers).text
                val json = JSONObject(raw)
                val html = json.optString("html", "")
                val hasNext = json.optBoolean("has_next", false) && page < 10
                val doc = Jsoup.parseBodyFragment(html, mainUrl)
                val items = parseGridElements(doc.select("article.item"))
                Pair(items, hasNext)
            } catch (_: Exception) {
                null
            }

            if (parsed != null && parsed.first.isNotEmpty()) {
                return newHomePageResponse(HomePageList(request.name, parsed.first), parsed.second)
            }

            // Fallback to HTML if AJAX fails on page 1
            if (page == 1) {
                val fallbackUrl = when {
                    dataUrl.contains("tab=3d") -> "$mainUrl/genre/3d/"
                    dataUrl.contains("tab=uncensored") -> "$mainUrl/genre/uncensored/"
                    else -> "$mainUrl/"
                }
                val doc = app.get(fallbackUrl, headers = baseHeaders).document
                val cards = doc.select(".dt-rat-grid article.item")
                    .ifEmpty { doc.select(".items article.item") }
                val items = parseGridElements(cards)
                val hasNext = hasNextPage(doc)
                return newHomePageResponse(HomePageList(request.name, items), hasNext)
            }

            return newHomePageResponse(HomePageList(request.name, emptyList()), false)
        }

        // 2. Standard WordPress / DooPlay archive & genre pages
        val pageUrl = if (page <= 1) {
            dataUrl
        } else {
            "${dataUrl.trimEnd('/')}/page/$page/"
        }

        val doc = app.get(pageUrl, headers = baseHeaders).document
        val items = LinkedHashMap<String, SearchResponse>()

        val gridCandidates = doc.select(".dt-rat-grid article.item")
            .ifEmpty { doc.select(".content .items article.item, article.item") }
            .filter { el -> el.parents().none { it.id() == "slider-master" } }

        for (card in parseGridElements(gridCandidates)) {
            items.putIfAbsent(card.url, card)
        }

        // Support list-style widgets if used on /recent-episodes/
        if (items.isEmpty()) {
            for (card in parsePopElements(doc.select(".dt-pop-list .dt-pop-item"))) {
                items.putIfAbsent(card.url, card)
            }
        }

        return newHomePageResponse(
            HomePageList(request.name, items.values.toList()),
            hasNextPage(doc)
        )
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return emptyList()

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val nonce = getSearchNonce(forceRefresh = false)
        if (!nonce.isNullOrBlank()) {
            val apiResult = fetchDooPlaySearchJson(encoded, nonce)
            if (apiResult != null) return apiResult

            // Retry once with a refreshed nonce
            val freshNonce = getSearchNonce(forceRefresh = true)
            if (!freshNonce.isNullOrBlank() && freshNonce != nonce) {
                val retryResult = fetchDooPlaySearchJson(encoded, freshNonce)
                if (retryResult != null) return retryResult
            }
        }

        return search(cleanQuery)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return emptyList()

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val searchUrl = "$mainUrl/?s=$encoded"
        val results = LinkedHashMap<String, SearchResponse>()

        try {
            val doc = app.get(searchUrl, headers = baseHeaders).document

            // Standard DooPlay search layout (.result-item)
            for (el in doc.select(".result-item")) {
                val item = parseResultItem(el) ?: continue
                results.putIfAbsent(item.url, item)
            }

            // Grid layout fallback (article.item)
            for (item in parseGridElements(doc.select(".items article.item, article.item"))) {
                results.putIfAbsent(item.url, item)
            }

            // Custom list layout fallback (.dt-pop-item)
            if (results.isEmpty()) {
                for (item in parsePopElements(doc.select(".dt-pop-item"))) {
                    results.putIfAbsent(item.url, item)
                }
            }
        } catch (_: Exception) {
        }

        // Fallback to live JSON search if HTML returned nothing
        if (results.isEmpty()) {
            val nonce = getSearchNonce(forceRefresh = false)
            if (!nonce.isNullOrBlank()) {
                val apiList = fetchDooPlaySearchJson(encoded, nonce).orEmpty()
                for (item in apiList) {
                    results.putIfAbsent(item.url, item)
                }
            }
        }

        return results.values.toList()
    }

    override suspend fun load(url: String): LoadResponse? {
        val fixedUrl = fixUrl(url)
        val res = app.get(fixedUrl, headers = baseHeaders)
        val doc = res.document
        val rawHtml = res.text

        val isEpisodePage = fixedUrl.contains("/episodes/")

        // Title extraction
        val rawTitle = doc.selectFirst("h1.epih1")?.text()?.trim()
            ?.ifBlank { null }
            ?: doc.selectFirst(".data h1, .sheader .data h1")?.text()?.trim()?.ifBlank { null }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?.substringBefore(" – Watch")?.substringBefore(" - Watch")
                ?.substringBefore(" – Hentaimama")
            ?: return null

        val title = cleanSeriesTitle(rawTitle)

        // Poster & backdrop
        val poster = doc.selectFirst(".episode-series-img img")?.getPosterUrl()
            ?: doc.selectFirst(".sheader .poster img, .poster img")?.getPosterUrl()
            ?: fixUrlNull(doc.selectFirst("meta[property=og:image]")?.attr("content"))

        val background = doc.selectFirst(".episode-gallery .g-item a[href]")?.attr("href")
            ?.let { fixUrlNull(it) }
            ?: doc.selectFirst(".galeria .g-item img")?.getPosterUrl()
            ?: poster

        // Rating
        val ratingText = doc.selectFirst(".dt_rating_vgs")?.text()?.trim()
            ?: doc.selectFirst(".starstruck-main")?.attr("data-rating")?.trim()
            ?: doc.selectFirst(".rating")?.text()?.trim()
        val parsedScore = extractRatingString(ratingText)?.let { Score.from10(it) }

        // Genres / tags & studio
        val tagsList = mutableListOf<String>()
        for (g in doc.select(".ep-genres a, .sgeneros a")) {
            val tag = g.text().trim()
            if (tag.isNotBlank() && !tagsList.contains(tag)) tagsList.add(tag)
        }
        val studio = extractMetaField(doc, "Studio")
        if (!studio.isNullOrBlank() && !tagsList.contains(studio)) {
            tagsList.add(studio)
        }

        // Release year
        val airedText = extractMetaField(doc, "Aired")
            ?: doc.selectFirst(".data .extra .date, .date")?.text()
            ?: doc.selectFirst(".dt-se-date")?.text()
        val year = YEAR_REGEX.find(airedText ?: "")?.value?.toIntOrNull()
            ?: YEAR_REGEX.find(rawHtml.substringBefore("</head>"))?.value?.toIntOrNull()

        // Plot / Description (includes hidden .ep-desc-more span, strips Read more button)
        val descClone = doc.selectFirst(".episode-desc")?.clone()
        descClone?.select(".ep-desc-toggle")?.remove()
        val plot = descClone?.text()?.trim()?.ifBlank { null }
            ?: doc.select(".wp-content p").joinToString("\n\n") { it.text().trim() }.trim().ifBlank { null }
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        // Episodes extraction
        val episodes = extractEpisodesFromDoc(doc).toMutableList()

        // If on an /episodes/ page without the episode list widget, check parent /tvshows/ URL
        if (episodes.isEmpty() && isEpisodePage) {
            val parentSeriesUrl = doc.selectFirst("#pag_episodes a[aria-label='Episodes list']")?.attr("href")
                ?.let { fixUrlNull(it) }
                ?: doc.selectFirst(".episode-series-img a[href*='/tvshows/']")?.attr("href")
                    ?.let { fixUrlNull(it) }
                ?: PART_OF_SERIES_URL_REGEX.find(rawHtml)?.groupValues?.get(1)
                    ?.replace("\\/", "/")?.let { fixUrlNull(it) }

            if (!parentSeriesUrl.isNullOrBlank() && parentSeriesUrl != fixedUrl) {
                try {
                    val seriesDoc = app.get(parentSeriesUrl, headers = baseHeaders).document
                    episodes.addAll(extractEpisodesFromDoc(seriesDoc))
                } catch (_: Exception) {
                }
            }
        }

        // Final fallback if no episode list was found
        if (episodes.isEmpty()) {
            val fallbackEpNum = TITLE_EP_REGEX.find(rawTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            episodes.add(
                newEpisode(fixedUrl) {
                    this.name = "Episode $fallbackEpNum"
                    this.episode = fallbackEpNum
                    this.posterUrl = poster
                }
            )
        } else if (episodes.all { it.episode != null }) {
            episodes.sortWith(compareBy({ it.season ?: 1 }, { it.episode ?: Int.MAX_VALUE }))
        }

        // Recommendations / Similar titles
        val recommendations = mutableListOf<SearchResponse>()
        val seenRecs = HashSet<String>()
        for (el in doc.select(".ep-similar .ep-sim-list a.ep-sim-card")) {
            val recUrl = fixUrlNull(el.attr("href")) ?: continue
            if (!seenRecs.add(recUrl)) continue
            val recName = el.selectFirst(".ep-sim-name")?.text()?.trim()?.ifBlank { null } ?: continue
            val recPoster = el.selectFirst(".ep-sim-poster img")?.getPosterUrl()
            val recRating = extractRatingString(el.selectFirst(".ep-sim-rating")?.text())
            val recYear = YEAR_REGEX.find(el.selectFirst(".ep-sim-meta")?.text() ?: "")?.value?.toIntOrNull()
            recommendations.add(
                newTvSeriesSearchResponse(recName, recUrl, TvType.NSFW) {
                    this.posterUrl = recPoster
                    this.year = recYear
                    this.score = recRating?.let { Score.from10(it) }
                }
            )
        }

        // Standard DooPlay related titles fallback (for /tvshows/ pages)
        if (recommendations.isEmpty()) {
            for (el in doc.select("#single_relacionados article")) {
                val a = el.selectFirst("a[href]") ?: continue
                val recUrl = fixUrlNull(a.attr("href")) ?: continue
                if (!seenRecs.add(recUrl)) continue
                val img = el.selectFirst("img")
                val recName = img?.attr("alt")?.trim()?.ifBlank { null }
                    ?: el.selectFirst(".data h3, h3")?.text()?.trim()?.ifBlank { null }
                    ?: continue
                recommendations.add(
                    newTvSeriesSearchResponse(cleanSeriesTitle(recName), recUrl, TvType.NSFW) {
                        this.posterUrl = img?.getPosterUrl()
                    }
                )
            }
        }

        return newTvSeriesLoadResponse(title, fixedUrl, TvType.NSFW, episodes) {
            this.posterUrl = poster
            this.backgroundPosterUrl = background
            this.plot = plot
            this.year = year
            this.tags = tagsList.ifEmpty { null }
            this.score = parsedScore
            this.recommendations = recommendations.ifEmpty { null }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val pageUrl = fixUrl(data)
        val res = app.get(pageUrl, headers = baseHeaders)
        var doc = res.document
        var htmlText = res.text

        // If a /tvshows/ URL was somehow sent directly, jump to its first episode
        if (!pageUrl.contains("/episodes/") && doc.select(".playex").isEmpty()) {
            val firstEpUrl = doc.selectFirst(".dt-se-list a.dt-se-item[href], #seasons ul.episodios li a[href*='/episodes/']")
                ?.attr("href")?.let { fixUrlNull(it) }
            if (!firstEpUrl.isNullOrBlank()) {
                val epRes = app.get(firstEpUrl, headers = baseHeaders)
                doc = epRes.document
                htmlText = epRes.text
            }
        }

        val seenEmbeds = Collections.synchronizedSet(mutableSetOf<String>())
        val seenStreams = Collections.synchronizedSet(mutableSetOf<String>())
        val seenSubs = Collections.synchronizedSet(mutableSetOf<String>())
        val foundAny = AtomicBoolean(false)

        // Map option number -> display label (e.g., 5 -> "mi-1", 3 -> "mi-2", 1 -> "mi-3")
        val mirrorLabels = LinkedHashMap<Int, String>()
        for (a in doc.select(".dt-mi-tabs a[href*='option-']")) {
            val idx = OPTION_ID_REGEX.find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val label = a.text().trim().ifBlank { "mi-$idx" }
            mirrorLabels[idx] = label
        }
        if (mirrorLabels.isEmpty()) {
            for (opt in doc.select(".dt-mi-select option[value*='option-']")) {
                val idx = OPTION_ID_REGEX.find(opt.attr("value"))?.groupValues?.get(1)?.toIntOrNull() ?: continue
                mirrorLabels[idx] = opt.text().trim().ifBlank { "mi-$idx" }
            }
        }
        if (mirrorLabels.isEmpty()) {
            for (box in doc.select(".playex [id^='option-']")) {
                val idx = OPTION_ID_REGEX.find(box.id())?.groupValues?.get(1)?.toIntOrNull() ?: continue
                mirrorLabels[idx] = "Mirror $idx"
            }
        }

        // Collect all embed tasks: Pair(url, label)
        val embedQueue = mutableListOf<Pair<String, String>>()

        // 1. Pre-rendered iframes/videos already inside .playex
        for (box in doc.select(".playex [id^='option-']")) {
            val idx = OPTION_ID_REGEX.find(box.id())?.groupValues?.get(1)?.toIntOrNull()
            val label = if (idx != null) mirrorLabels[idx] ?: "Mirror $idx" else "Mirror"
            for (iframe in box.select("iframe")) {
                val src = iframe.attr("src").ifBlank { iframe.attr("data-src") }
                val clean = cleanUrl(src)
                if (clean != null && !isAdUrl(clean) && seenEmbeds.add(clean)) {
                    embedQueue.add(clean to label)
                }
            }
            for (source in box.select("video source[src], video[src]")) {
                val src = cleanUrl(source.attr("src")) ?: continue
                if (emitStream(src, label, pageUrl, source.attr("label").ifBlank { source.attr("size") }, seenStreams, callback)) {
                    foundAny.set(true)
                }
            }
        }

        // Fallback if .playex had an iframe outside #option-*
        for (iframe in doc.select(".playex iframe")) {
            val src = iframe.attr("src").ifBlank { iframe.attr("data-src") }
            val clean = cleanUrl(src)
            if (clean != null && !isAdUrl(clean) && seenEmbeds.add(clean)) {
                embedQueue.add(clean to "Mirror")
            }
        }

        // 2. Lazy-loaded mirrors via WordPress admin-ajax.php (action=get_player_contents)
        val postId = extractPostId(doc, htmlText)
        val ajaxEndpoint = AJAX_URL_REGEX.find(htmlText)?.groupValues?.get(1)
            ?: "$mainUrl/wp-admin/admin-ajax.php"

        if (!postId.isNullOrBlank() && mirrorLabels.isNotEmpty()) {
            val ajaxHeaders = baseHeaders + mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Origin" to mainUrl,
                "Referer" to pageUrl,
                "Accept" to "application/json, text/javascript, */*; q=0.01"
            )

            val resolvedFragments = LinkedHashMap<Int, String>()
            val firstIdx = mirrorLabels.keys.first()

            // First AJAX call — often returns the full array of mirrors at once
            val firstMap = fetchPlayerContents(ajaxEndpoint, postId, firstIdx, ajaxHeaders)
            resolvedFragments.putAll(firstMap)

            // Fetch any remaining mirror slots not returned by the first request
            val missing = mirrorLabels.keys.filter { !resolvedFragments.containsKey(it) }
            if (missing.isNotEmpty()) {
                val extraResults = missing.amap { optIdx ->
                    optIdx to fetchPlayerContents(ajaxEndpoint, postId, optIdx, ajaxHeaders)
                }
                for ((optIdx, map) in extraResults) {
                    if (map.containsKey(optIdx)) {
                        resolvedFragments[optIdx] = map[optIdx]!!
                    }
                    for ((k, v) in map) {
                        resolvedFragments.putIfAbsent(k, v)
                    }
                }
            }

            // Parse HTML fragments from AJAX responses
            for ((optIdx, fragment) in resolvedFragments) {
                val label = mirrorLabels[optIdx] ?: "Mirror $optIdx"
                val fragDoc = Jsoup.parseBodyFragment(fragment, mainUrl)
                val unescapedFrag = unescapeJsText(fragment)

                for (iframe in fragDoc.select("iframe")) {
                    val src = iframe.attr("src").ifBlank { iframe.attr("data-src") }
                    val clean = cleanUrl(src)
                    if (clean != null && !isAdUrl(clean) && seenEmbeds.add(clean)) {
                        embedQueue.add(clean to label)
                    }
                }

                for (source in fragDoc.select("video source[src], video[src]")) {
                    val src = cleanUrl(source.attr("src")) ?: continue
                    val qLabel = source.attr("label").ifBlank { source.attr("size") }.ifBlank { source.attr("res") }
                    if (emitStream(src, label, pageUrl, qLabel, seenStreams, callback)) {
                        foundAny.set(true)
                    }
                }

                for (track in fragDoc.select("track[src]")) {
                    val subUrl = cleanUrl(track.attr("src")) ?: continue
                    val subLang = track.attr("label").ifBlank { track.attr("srclang") }.ifBlank { "English" }
                    if (seenSubs.add(subUrl)) {
                        subtitleCallback.invoke(newSubtitleFile(subLang, subUrl))
                    }
                }

                // Direct media URL regex fallback inside AJAX HTML snippet
                extractInlineMediaFromText(
                    text = unescapedFrag,
                    label = label,
                    referer = pageUrl,
                    seenStreams = seenStreams,
                    seenSubs = seenSubs,
                    subtitleCallback = subtitleCallback,
                    callback = callback,
                    foundAny = foundAny
                )
            }
        }

        // 3. Resolve all discovered embeds in parallel
        embedQueue.amap { (embedUrl, label) ->
            resolveEmbed(
                embedUrl = embedUrl,
                referer = pageUrl,
                label = label,
                depth = 0,
                seenEmbeds = seenEmbeds,
                seenStreams = seenStreams,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback,
                foundAny = foundAny
            )
        }

        return foundAny.get()
    }

    private suspend fun resolveEmbed(
        embedUrl: String,
        referer: String,
        label: String,
        depth: Int,
        seenEmbeds: MutableSet<String>,
        seenStreams: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
        foundAny: AtomicBoolean
    ) {
        if (depth > 2 || isAdUrl(embedUrl)) return

        // Direct .mp4 / .m3u8 URL
        val lower = embedUrl.lowercase(Locale.US)
        if (lower.contains(".mp4") || lower.contains(".m3u8")) {
            if (!lower.contains("dt_embed=") && !lower.contains("player.php")) {
                if (emitStream(embedUrl, label, referer, null, seenStreams, callback)) {
                    foundAny.set(true)
                    return
                }
            }
        }

        val isInternalEmbed = lower.contains("hentaimama") ||
            embedUrl.startsWith(mainUrl) ||
            lower.contains("dt_embed=") ||
            lower.contains("player.php")

        if (isInternalEmbed) {
            extractInternalEmbed(
                embedUrl = embedUrl,
                referer = referer,
                label = label,
                depth = depth,
                seenEmbeds = seenEmbeds,
                seenStreams = seenStreams,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback,
                foundAny = foundAny
            )
            return
        }

        // External host -> try CloudStream built-in extractors first
        val extracted = try {
            loadExtractor(embedUrl, referer, subtitleCallback, callback)
        } catch (_: Exception) {
            false
        }

        if (extracted) {
            foundAny.set(true)
        } else {
            // Fallback HTML/JS scrape if extractor doesn't recognize the host
            extractInternalEmbed(
                embedUrl = embedUrl,
                referer = referer,
                label = label,
                depth = depth,
                seenEmbeds = seenEmbeds,
                seenStreams = seenStreams,
                seenSubs = seenSubs,
                subtitleCallback = subtitleCallback,
                callback = callback,
                foundAny = foundAny
            )
        }
    }

    private suspend fun extractInternalEmbed(
        embedUrl: String,
        referer: String,
        label: String,
        depth: Int,
        seenEmbeds: MutableSet<String>,
        seenStreams: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
        foundAny: AtomicBoolean
    ) {
        val response = try {
            app.get(
                embedUrl,
                headers = baseHeaders + mapOf("Referer" to referer),
                referer = referer
            )
        } catch (_: Exception) {
            return
        }

        val contentType = response.headers["Content-Type"]?.lowercase(Locale.US).orEmpty()
        if (contentType.startsWith("video/") || contentType.contains("mpegurl")) {
            if (emitStream(embedUrl, label, referer, null, seenStreams, callback)) {
                foundAny.set(true)
            }
            return
        }

        val bodyText = response.text
        val unescapedBody = unescapeJsText(bodyText)
        val embedDoc = response.document

        // 1. HTML5 <video> / <source> elements (handles dt_embed=r2-mp4 multi-quality tags)
        for (source in embedDoc.select("video source[src], video[src]")) {
            val src = cleanUrl(source.attr("src").ifBlank { source.attr("data-src") }) ?: continue
            val qLabel = source.attr("label")
                .ifBlank { source.attr("size") }
                .ifBlank { source.attr("res") }
                .ifBlank { source.attr("title") }
            if (emitStream(src, label, embedUrl, qLabel, seenStreams, callback)) {
                foundAny.set(true)
            }
        }

        // 2. HTML5 <track> subtitles
        for (track in embedDoc.select("track[src]")) {
            val subUrl = cleanUrl(track.attr("src")) ?: continue
            val subLang = track.attr("label")
                .ifBlank { track.attr("srclang") }
                .ifBlank { "English" }
            if (seenSubs.add(subUrl)) {
                subtitleCallback.invoke(newSubtitleFile(subLang, subUrl))
            }
        }

        // 3. JS player configs (JWPlayer / Plyr / Video.js) + direct MP4/M3U8 & VTT/SRT regex
        extractInlineMediaFromText(
            text = unescapedBody,
            label = label,
            referer = embedUrl,
            seenStreams = seenStreams,
            seenSubs = seenSubs,
            subtitleCallback = subtitleCallback,
            callback = callback,
            foundAny = foundAny
        )

        // 4. Nested iframe fallback
        for (iframe in embedDoc.select("iframe")) {
            val nested = cleanUrl(iframe.attr("src").ifBlank { iframe.attr("data-src") }) ?: continue
            if (!isAdUrl(nested) && seenEmbeds.add(nested)) {
                resolveEmbed(
                    embedUrl = nested,
                    referer = embedUrl,
                    label = label,
                    depth = depth + 1,
                    seenEmbeds = seenEmbeds,
                    seenStreams = seenStreams,
                    seenSubs = seenSubs,
                    subtitleCallback = subtitleCallback,
                    callback = callback,
                    foundAny = foundAny
                )
            }
        }
    }

    private suspend fun extractInlineMediaFromText(
        text: String,
        label: String,
        referer: String,
        seenStreams: MutableSet<String>,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
        foundAny: AtomicBoolean
    ) {
        // Structured source objects with optional quality label
        for (match in SOURCE_OBJ_REGEX.findAll(text)) {
            val block = match.value
            val mediaUrl = cleanUrl(match.groupValues[1]) ?: continue
            val qLabel = LABEL_KV_REGEX.find(block)?.groupValues?.get(1)
            if (emitStream(mediaUrl, label, referer, qLabel, seenStreams, callback)) {
                foundAny.set(true)
            }
        }

        // Key-value media URLs
        for (match in MEDIA_KV_REGEX.findAll(text)) {
            val mediaUrl = cleanUrl(match.groupValues[1]) ?: continue
            if (emitStream(mediaUrl, label, referer, null, seenStreams, callback)) {
                foundAny.set(true)
            }
        }

        // Raw .mp4 / .m3u8 URLs
        for (match in RAW_MEDIA_REGEX.findAll(text)) {
            val mediaUrl = cleanUrl(match.value) ?: continue
            if (emitStream(mediaUrl, label, referer, null, seenStreams, callback)) {
                foundAny.set(true)
            }
        }

        // JS subtitle objects
        for (match in SUB_OBJ_REGEX.findAll(text)) {
            val block = match.value
            val subUrl = cleanUrl(match.groupValues[1]) ?: continue
            val subLang = SUB_LANG_REGEX.find(block)?.groupValues?.get(1)?.trim() ?: "English"
            if (seenSubs.add(subUrl)) {
                subtitleCallback.invoke(newSubtitleFile(subLang, subUrl))
            }
        }

        // Raw .vtt / .srt URLs
        for (match in SUB_RAW_REGEX.findAll(text)) {
            val subUrl = cleanUrl(match.value) ?: continue
            if (seenSubs.add(subUrl)) {
                subtitleCallback.invoke(newSubtitleFile("English", subUrl))
            }
        }
    }

    private suspend fun emitStream(
        rawUrl: String,
        serverLabel: String,
        referer: String,
        qualityLabel: String?,
        seenStreams: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val clean = cleanUrl(rawUrl) ?: return false
        val lower = clean.lowercase(Locale.US)
        if (isAdUrl(clean)) return false
        if (JUNK_MEDIA_KEYWORDS.any { lower.contains(it) }) return false
        if (!lower.contains(".mp4") && !lower.contains(".m3u8")) return false
        if (!seenStreams.add(clean)) return false

        val isHls = lower.contains(".m3u8")
        val linkType = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
        val quality = parseQuality(qualityLabel, clean)
        val origin = extractOrigin(referer)
        val displayName = if (!qualityLabel.isNullOrBlank()) {
            "$name - $serverLabel ($qualityLabel)"
        } else {
            "$name - $serverLabel"
        }

        callback.invoke(
            newExtractorLink(name, displayName, clean, linkType) {
                this.referer = referer
                this.quality = quality
                this.headers = mapOf(
                    "Referer" to referer,
                    "Origin" to origin,
                    "User-Agent" to DEFAULT_USER_AGENT
                )
            }
        )
        return true
    }

    private suspend fun fetchPlayerContents(
        ajaxUrl: String,
        postId: String,
        optionIndex: Int,
        headers: Map<String, String>
    ): Map<Int, String> {
        val out = LinkedHashMap<Int, String>()
        val raw = try {
            app.post(
                ajaxUrl,
                headers = headers,
                referer = headers["Referer"],
                data = mapOf(
                    "action" to "get_player_contents",
                    "a" to postId,
                    "i" to optionIndex.toString()
                )
            ).text.trim()
        } catch (_: Exception) {
            return out
        }

        if (raw.isBlank()) return out

        try {
            if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val snippet = arr.optString(i, "").trim()
                    if (snippet.isNotBlank() && snippet != "null" && snippet != "false") {
                        out[i + 1] = snippet
                    }
                }
            } else if (raw.startsWith("{")) {
                val obj = JSONObject(raw)
                val zeroKey = (optionIndex - 1).toString()
                val oneKey = optionIndex.toString()
                val zeroVal = obj.optString(zeroKey, "").trim()
                val oneVal = obj.optString(oneKey, "").trim()
                if (zeroVal.isNotBlank() && zeroVal != "null" && zeroVal != "false") {
                    out[optionIndex] = zeroVal
                } else if (oneVal.isNotBlank() && oneVal != "null" && oneVal != "false") {
                    out[optionIndex] = oneVal
                } else {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val idx = key.toIntOrNull() ?: continue
                        val snippet = obj.optString(key, "").trim()
                        if (snippet.isNotBlank() && snippet != "null" && snippet != "false") {
                            out[idx + 1] = snippet
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        return out
    }

    private suspend fun getSearchNonce(forceRefresh: Boolean): String? {
        if (!forceRefresh) {
            cachedNonce?.let { return it }
        }
        return try {
            val html = app.get("$mainUrl/", headers = baseHeaders).text
            val nonce = NONCE_REGEX.find(html)?.groupValues?.get(1)
            if (!nonce.isNullOrBlank()) {
                cachedNonce = nonce
            }
            nonce
        } catch (_: Exception) {
            cachedNonce
        }
    }

    private suspend fun fetchDooPlaySearchJson(
        encodedQuery: String,
        nonce: String
    ): List<SearchResponse>? {
        return try {
            val apiUrl = "$mainUrl/wp-json/dooplay/search/?keyword=$encodedQuery&nonce=$nonce"
            val raw = app.get(
                apiUrl,
                headers = baseHeaders + mapOf("Referer" to "$mainUrl/")
            ).text.trim()

            if (raw.isBlank() || raw == "[]" || raw == "{}") return emptyList()

            val results = LinkedHashMap<String, SearchResponse>()
            if (raw.startsWith("{")) {
                val obj = JSONObject(raw)
                // WordPress REST error response (e.g., expired nonce)
                if (obj.has("code") && obj.has("message") && !obj.has("url")) {
                    return null
                }
                if (obj.has("error")) return emptyList()

                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = obj.optJSONObject(key) ?: continue
                    val title = item.optString("title", "").trim()
                    val href = fixUrlNull(item.optString("url", "").trim()) ?: continue
                    if (!isContentUrl(href) || title.isBlank()) continue

                    val poster = fixUrlNull(item.optString("img", "").trim())
                    val extra = item.optJSONObject("extra")
                    val year = YEAR_REGEX.find(extra?.optString("date", "") ?: "")?.value?.toIntOrNull()
                    val rating = extractRatingString(extra?.optString("imdb", ""))

                    results.putIfAbsent(
                        href,
                        newTvSeriesSearchResponse(cleanSeriesTitle(title), href, TvType.NSFW) {
                            this.posterUrl = poster
                            this.year = year
                            this.score = rating?.let { Score.from10(it) }
                        }
                    )
                }
            } else if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title", "").trim()
                    val href = fixUrlNull(item.optString("url", "").trim()) ?: continue
                    if (!isContentUrl(href) || title.isBlank()) continue
                    results.putIfAbsent(
                        href,
                        newTvSeriesSearchResponse(cleanSeriesTitle(title), href, TvType.NSFW) {
                            this.posterUrl = fixUrlNull(item.optString("img", "").trim())
                        }
                    )
                }
            }

            results.values.toList()
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun parseGridElements(elements: List<Element>): List<SearchResponse> {
        val list = LinkedHashMap<String, SearchResponse>()
        for (el in elements) {
            if (el.hasClass("dt-ad-native")) continue
            if (el.selectFirst(".dt-ad-native-box, .tag-ad") != null) continue

            val linkEl = el.selectFirst("div.data h3 a[href]")
                ?: el.selectFirst("div.poster a[href]")
                ?: el.selectFirst("div.image a[href]")
                ?: continue

            val href = fixUrlNull(linkEl.attr("href")) ?: continue
            if (!isContentUrl(href)) continue

            val title = el.selectFirst("div.data h3 a")?.text()?.trim()?.ifBlank { null }
                ?: el.selectFirst("h3.title")?.text()?.trim()?.ifBlank { null }
                ?: el.selectFirst("div.poster img")?.attr("alt")?.trim()?.ifBlank { null }
                ?: continue

            val poster = el.selectFirst("div.poster img, div.image img")?.getPosterUrl()
            val rating = extractRatingString(el.selectFirst("div.rating")?.text())
            val yearText = el.select(".card-tags .tag").text()
                .ifBlank { el.selectFirst("div.data span")?.text().orEmpty() }
            val year = YEAR_REGEX.find(yearText)?.value?.toIntOrNull()

            list.putIfAbsent(
                href,
                newTvSeriesSearchResponse(cleanSeriesTitle(title), href, TvType.NSFW) {
                    this.posterUrl = poster
                    this.year = year
                    this.score = rating?.let { Score.from10(it) }
                }
            )
        }
        return list.values.toList()
    }

    private suspend fun parsePopElements(elements: List<Element>): List<SearchResponse> {
        val list = LinkedHashMap<String, SearchResponse>()
        for (el in elements) {
            val rawHref = el.attr("href")
                .ifBlank { el.attr("data-href") }
                .ifBlank { el.selectFirst("a.dt-pop-title")?.attr("href").orEmpty() }
            val href = fixUrlNull(rawHref) ?: continue
            if (!isContentUrl(href)) continue

            val title = el.selectFirst(".dt-pop-title")?.text()?.trim()?.ifBlank { null }
                ?: el.selectFirst("img")?.attr("alt")?.trim()?.ifBlank { null }
                ?: continue

            val poster = el.selectFirst(".dt-pop-poster img")?.getPosterUrl()
            val rating = extractRatingString(el.selectFirst(".dt-pop-rating")?.text())
            val year = YEAR_REGEX.find(el.selectFirst(".dt-pop-meta")?.text() ?: "")?.value?.toIntOrNull()

            list.putIfAbsent(
                href,
                newTvSeriesSearchResponse(cleanSeriesTitle(title), href, TvType.NSFW) {
                    this.posterUrl = poster
                    this.year = year
                    this.score = rating?.let { Score.from10(it) }
                }
            )
        }
        return list.values.toList()
    }

    private suspend fun parseResultItem(el: Element): SearchResponse? {
        val linkEl = el.selectFirst(".details .title a[href]")
            ?: el.selectFirst(".thumbnail a[href]")
            ?: el.selectFirst("a[href]")
            ?: return null

        val href = fixUrlNull(linkEl.attr("href")) ?: return null
        if (!isContentUrl(href)) return null

        val title = el.selectFirst(".details .title a")?.text()?.trim()?.ifBlank { null }
            ?: el.selectFirst("img")?.attr("alt")?.trim()?.ifBlank { null }
            ?: return null

        val poster = el.selectFirst(".thumbnail img, img")?.getPosterUrl()
        val year = YEAR_REGEX.find(el.selectFirst(".meta .year, .meta")?.text() ?: "")?.value?.toIntOrNull()
        val rating = extractRatingString(el.selectFirst(".meta .rating, .rating")?.text())

        return newTvSeriesSearchResponse(cleanSeriesTitle(title), href, TvType.NSFW) {
            this.posterUrl = poster
            this.year = year
            this.score = rating?.let { Score.from10(it) }
        }
    }

    private suspend fun extractEpisodesFromDoc(doc: Document): List<Episode> {
        val episodes = mutableListOf<Episode>()
        val seenUrls = HashSet<String>()

        // 1. Custom Hentaimama series episodes widget (.dt-se-list a.dt-se-item)
        for (el in doc.select(".dt-se-list a.dt-se-item")) {
            val epUrl = fixUrlNull(el.attr("href")) ?: continue
            if (!seenUrls.add(epUrl)) continue

            val epNumText = el.selectFirst(".dt-se-num")?.text()?.trim().orEmpty()
            val epTitle = el.selectFirst(".dt-se-title")?.text()?.trim()?.ifBlank { null }
            val epNum = NUMBER_REGEX.find(epNumText)?.groupValues?.get(1)?.toIntOrNull()
                ?: TITLE_EP_REGEX.find(epTitle.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            val epPoster = el.selectFirst(".dt-se-thumb img")?.getPosterUrl()
            val epDesc = el.selectFirst(".dt-se-desc")?.text()?.trim()?.ifBlank { null }
            val epDate = parseDateMillis(el.selectFirst(".dt-se-date")?.text())

            episodes.add(
                newEpisode(epUrl) {
                    this.name = epTitle ?: epNum?.let { "Episode $it" }
                    this.season = 1
                    this.episode = epNum
                    this.posterUrl = epPoster
                    this.description = epDesc
                    this.date = epDate
                }
            )
        }

        if (episodes.isNotEmpty()) return episodes

        // 2. Standard DooPlay #seasons layout fallback (for /tvshows/ pages)
        for (seasonBlock in doc.select("#seasons .se-c")) {
            val seasonNum = NUMBER_REGEX.find(seasonBlock.selectFirst(".se-q .se-t")?.text().orEmpty())
                ?.groupValues?.get(1)?.toIntOrNull() ?: 1

            for (li in seasonBlock.select("ul.episodios li")) {
                val a = li.selectFirst(".episodiotitle a[href]") ?: continue
                val epUrl = fixUrlNull(a.attr("href")) ?: continue
                if (!seenUrls.add(epUrl)) continue

                val numerando = li.selectFirst(".numerando")?.text()?.trim().orEmpty()
                val epNum = if (numerando.contains("-")) {
                    NUMBER_REGEX.find(numerando.substringAfter("-"))?.groupValues?.get(1)?.toIntOrNull()
                } else {
                    NUMBER_REGEX.find(numerando)?.groupValues?.get(1)?.toIntOrNull()
                }
                val epTitle = a.text().trim().ifBlank { null }
                val epPoster = li.selectFirst(".imagen img")?.getPosterUrl()
                val epDate = parseDateMillis(li.selectFirst(".episodiotitle .date")?.text())

                episodes.add(
                    newEpisode(epUrl) {
                        this.name = epTitle ?: epNum?.let { "Episode $it" }
                        this.season = seasonNum
                        this.episode = epNum
                        this.posterUrl = epPoster
                        this.date = epDate
                    }
                )
            }
        }

        return episodes
    }

    private fun extractPostId(doc: Document, htmlText: String): String? {
        POST_ID_JS_REGEX.find(htmlText)?.groupValues?.get(1)?.let { return it }
        doc.selectFirst("#report-video input[name=idpost]")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        doc.selectFirst("#dt-dl-modal")?.attr("data-post")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        POST_ID_BODY_REGEX.find(doc.body().className())?.groupValues?.get(1)?.let { return it }
        val shortlink = doc.selectFirst("link[rel=shortlink]")?.attr("href").orEmpty()
        POST_ID_SHORTLINK_REGEX.find(shortlink)?.groupValues?.get(1)?.let { return it }
        POST_ID_CACHE_REGEX.find(htmlText)?.groupValues?.get(1)?.let { return it }
        return null
    }

    private fun extractMetaField(doc: Document, labelPrefix: String): String? {
        for (field in doc.select(".episode-meta-grid .ep-meta-field")) {
            val lbl = field.selectFirst(".ep-meta-label")?.text()?.trim().orEmpty()
            if (lbl.startsWith(labelPrefix, ignoreCase = true)) {
                return field.selectFirst(".ep-meta-value")?.text()?.trim()?.ifBlank { null }
            }
        }
        return null
    }

    private fun hasNextPage(doc: Document): Boolean {
        return doc.selectFirst(
            "link[rel=next], .pagination a.arrow_pag, .pagination a.next, " +
                ".pagination span.current + a, .nav-previous a, a.nextpostslink"
        ) != null
    }

    private fun Element.getPosterUrl(): String? {
        val candidates = listOf(
            attr("data-src"),
            attr("data-lazy-src"),
            attr("data-original"),
            attr("src")
        )
        for (c in candidates) {
            val trimmed = c.trim()
            if (trimmed.isNotBlank() &&
                !trimmed.startsWith("data:") &&
                !trimmed.contains("loading.gif")
            ) {
                return fixUrlNull(trimmed)
            }
        }
        val srcset = attr("srcset").trim()
        if (srcset.isNotBlank()) {
            val lastUrl = srcset.split(",").lastOrNull()?.trim()?.substringBefore(" ")
            if (!lastUrl.isNullOrBlank()) return fixUrlNull(lastUrl)
        }
        return null
    }

    private fun cleanSeriesTitle(raw: String): String {
        return raw.replace(EP_SUFFIX_REGEX, "").trim()
    }

    private fun extractRatingString(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return RATING_REGEX.find(raw)?.groupValues?.get(1)
    }

    private fun isContentUrl(url: String): Boolean {
        return url.contains("/tvshows/") || url.contains("/episodes/")
    }

    private fun isAdUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return AD_KEYWORDS.any { lower.contains(it) }
    }

    private fun unescapeJsText(raw: String): String {
        return raw
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003d", "=")
            .replace("\\u002f", "/")
            .replace("&amp;", "&")
    }

    private fun cleanUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val decoded = unescapeJsText(raw).trim()
        return when {
            decoded.startsWith("http://") || decoded.startsWith("https://") -> decoded
            decoded.startsWith("//") -> "https:$decoded"
            decoded.startsWith("/") -> "$mainUrl$decoded"
            else -> fixUrlNull(decoded)
        }
    }

    private fun extractOrigin(url: String): String {
        return try {
            val uri = URI(url)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.host}"
            } else {
                mainUrl
            }
        } catch (_: Exception) {
            mainUrl
        }
    }

    private fun parseQuality(label: String?, url: String): Int {
        val combined = "${label.orEmpty()} $url".lowercase(Locale.US)
        return when {
            combined.contains("2160") || combined.contains("4k") -> Qualities.P2160.value
            combined.contains("1440") -> Qualities.P1440.value
            combined.contains("1080") -> Qualities.P1080.value
            combined.contains("720") -> Qualities.P720.value
            combined.contains("480") -> Qualities.P480.value
            combined.contains("360") -> Qualities.P360.value
            combined.contains("240") -> Qualities.P240.value
            else -> Qualities.Unknown.value
        }
    }

    private fun parseDateMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(".", "")
        val patterns = listOf("MMM dd, yyyy", "MMM d, yyyy", "yyyy-MM-dd")
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.isLenient = false
                val date = sdf.parse(cleaned)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
