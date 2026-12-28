package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException

class JavtifulProvider : MainAPI() {

    override var mainUrl = "https://javtiful.com"
    override var name = "Javtiful"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val SUBTITLECAT_URL = "https://www.subtitlecat.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val FC2_REGEX =
            Regex("""(?i)(?<![a-z0-9])fc2[-_\s.]*(?:ppv[-_\s.]*)?(\d{5,9})(?!\d)""")
        private val DATE_CODE_REGEX =
            Regex("""(?<![0-9])(\d{6})[-_](\d{2,4})(?!\d)""")
        private val HEYZO_REGEX =
            Regex("""(?i)(?<![a-z0-9])heyzo[-_\s.]*(\d{3,5})(?!\d)""")
        private val HYPHEN_CODE_REGEX =
            Regex("""(?i)(?<![a-z0-9])([a-z][a-z0-9]{0,7})[-_](\d{2,6})(?!\d)""")
        private val COMPACT_CODE_REGEX =
            Regex("""(?i)(?<![a-z0-9])([a-z]{2,8})(\d{3,6})(?!\d)""")

        private val SKIP_CODE_PREFIXES = setOf(
            "part", "vol", "ep", "episode", "cd", "disc", "disk", "ch", "chapter",
            "season", "year", "ver", "version", "id", "vid", "no", "p", "h", "x",
            "mp", "av", "ac", "aac", "fps", "k", "s", "fc2", "ppv", "heyzo",
            "step", "day", "days", "age", "top"
        )

        private val SKIP_COMPACT_PREFIXES = SKIP_CODE_PREFIXES + setOf(
            "web", "hd", "fhd", "uhd", "mkv", "avi", "dvd", "iso", "raw", "cam",
            "rip", "win", "mac", "utf", "bit", "cpu", "gpu", "eng", "sub", "img",
            "jpg", "png"
        )

        private val TITLE_STOP_WORDS = setOf(
            "the", "and", "for", "with", "from", "that", "this", "are", "was",
            "you", "your", "her", "his", "she", "him", "who", "into", "part",
            "full", "hd", "fhd", "jav", "free", "watch", "online", "video",
            "videos", "thumbnail", "reducing", "mosaic", "uncensored", "censored",
            "javtiful", "preview"
        )

        private val HINDI_LABEL_REGEX =
            Regex("""(?i)(?:^|[^a-z])(hindi|hin|hi[-_]in)(?:$|[^a-z])""")
        private val HINDI_SUB_URL_REGEX =
            Regex("""(?i)(?:[-_.]hi(?:[-_]in)?|hindi)\.(?:srt|vtt)(?:$|\?)""")
        private val RAW_HINDI_SRT_REGEX =
            Regex("""(?i)(?:https?://[^"'\s<>]+|/?subs/[^"'\s<>]+|[^/"'\s<>]+)[-_.](?:hi|hi-in|hindi)\.(?:srt|vtt)(?:\?[^"'\s<>]*)?""")

        private val NON_HINDI_EXACT_LANGS = setOf(
            "en", "eng", "ja", "jp", "jpn", "zh", "zh-cn", "zh-tw", "chi", "zho",
            "ko", "kor", "id", "ind", "vi", "vie", "th", "tha", "ms", "msa", "may",
            "tl", "tgl", "fil", "es", "spa", "fr", "fra", "fre", "de", "deu", "ger",
            "pt", "pt-br", "por", "ru", "rus", "ar", "ara", "it", "ita", "nl", "nld",
            "dut", "tr", "tur", "fa", "fas", "per", "ur", "urd", "bn", "ben", "ta",
            "tam", "te", "tel", "ml", "mal", "kn", "kan", "mr", "mar", "gu", "guj",
            "pa", "pan", "ne", "nep", "si", "sin", "pl", "pol", "uk", "ukr", "cs",
            "ces", "cze", "sv", "swe", "no", "nor", "da", "dan", "fi", "fin", "el",
            "ell", "gre", "he", "iw", "heb", "ro", "ron", "rum", "hu", "hun"
        )

        private val NON_HINDI_LABEL_REGEX = Regex(
            """(?i)(?:^|[^a-z])(eng|english|jpn|japanese|chi|zho|chinese|kor|korean|ind|indonesian|vie|vietnamese|tha|thai|malay|filipino|tagalog|spa|spanish|fra|fre|french|deu|ger|german|por|portuguese|rus|russian|ara|arabic|ita|italian|nld|dut|dutch|tur|turkish|fas|per|persian|farsi|urd|urdu|ben|bengali|tam|tamil|tel|telugu|mal|malayalam|kan|kannada|mar|marathi|guj|gujarati|pan|punjabi|nep|nepali|sin|sinhala|sinhalese|pol|polish|ukr|ukrainian|ces|cze|czech|swe|swedish|nor|norwegian|dan|danish|fin|finnish|ell|gre|greek|heb|hebrew|ron|rum|romanian|hun|hungarian|hinglish)(?:$|[^a-z])"""
        )

        private val NON_HINDI_URL_REGEX = Regex(
            """(?i)[-_./](?:en|eng|english|ja|jp|jpn|zh|zh-cn|zh-tw|chi|ko|kor|id|ind|vi|vie|th|tha|ms|tl|es|spa|fr|fra|de|deu|ger|pt|pt-br|ru|rus|ar|ara|it|tr|ur|bn|ta|te|ml|kn|mr|gu|pa|pl|uk|cs|sv|no|da|fi|el|he|iw|ro|hu)\.(?:srt|vtt|ass|ssa)(?:$|\?)"""
        )
    }

    private data class TitleMatchSpec(
        val queryCandidates: List<String>,
        val matchRegexes: List<Regex>,
        val fallbackTokens: List<String>
    )

    private data class SubtitleCandidate(
        val title: String,
        val url: String,
        val ratingScore: Int,
        val languages: Int,
        val downloads: Int
    )

    private val requestHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/",
            "Accept-Language" to "en-US,en;q=0.9"
        )

    private val imageHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$mainUrl/"
        )

    private val subtitleCatHeaders: Map<String, String>
        get() = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to "$SUBTITLECAT_URL/",
            "Accept-Language" to "en-US,en;q=0.9,hi;q=0.8"
        )

    override val mainPage = mainPageOf(
        // Main & Video Feeds
        "$mainUrl/foryou" to "For You",
        "$mainUrl/videos" to "Latest Videos",
        "$mainUrl/censored" to "Censored",
        "$mainUrl/uncensored" to "Uncensored",
        "$mainUrl/reducing-mosaic" to "Reducing Mosaic",
        "$mainUrl/ai-uncensored" to "AI Uncensored",
        "$mainUrl/trending" to "Popular This Week",
        "$mainUrl/videos?sort=most_viewed" to "Most Viewed",
        "$mainUrl/videos?sort=most_liked" to "Most Liked",
        "$mainUrl/shorts" to "Shorts",

        // Explore Categories (from HTML)
        "$mainUrl/category/big-tits" to "Category: Big Tits",
        "$mainUrl/category/beautiful-girl" to "Category: Beautiful Girl",
        "$mainUrl/category/married-woman" to "Category: Married Woman",
        "$mainUrl/category/amateur" to "Category: Amateur",
        "$mainUrl/category/mature-woman" to "Category: Mature Woman",
        "$mainUrl/category/drama" to "Category: Drama",
        "$mainUrl/category/affair" to "Category: Affair",
        "$mainUrl/category/office-lady" to "Category: Office Lady",

        // Top Studios / Channels (from HTML)
        "$mainUrl/channel/fc2ppv" to "Studio: FC2PPV",
        "$mainUrl/channel/s1-no1-style" to "Studio: S1 NO.1 STYLE",
        "$mainUrl/channel/madonna" to "Studio: Madonna",
        "$mainUrl/channel/moodyz" to "Studio: MOODYZ",
        "$mainUrl/channel/sod-create" to "Studio: SOD Create",
        "$mainUrl/channel/idea-pocket" to "Studio: IDEA POCKET",
        "$mainUrl/channel/attackers" to "Studio: Attackers",
        "$mainUrl/channel/hunter" to "Studio: Hunter",
        "$mainUrl/channel/prestige" to "Studio: PRESTIGE",
        "$mainUrl/channel/venus" to "Studio: Venus",
        "$mainUrl/channel/planet-plus" to "Studio: Planet Plus",
        "$mainUrl/channel/caribbean" to "Studio: Caribbean",

        // Top Actresses (from HTML)
        "$mainUrl/actress/hatano-yui" to "Actress: Hatano Yui",
        "$mainUrl/actress/iioka-kanako" to "Actress: Iioka Kanako",
        "$mainUrl/actress/misono-waka" to "Actress: Misono Waka",
        "$mainUrl/actress/yayoi-mizuki" to "Actress: Yayoi Mizuki",
        "$mainUrl/actress/minatsuki-hikaru" to "Actress: Minatsuki Hikaru",
        "$mainUrl/actress/hanazawa-himari" to "Actress: Hanazawa Himari",
        "$mainUrl/actress/tenma-yui" to "Actress: Tenma Yui",
        "$mainUrl/actress/kuramoto-sumire" to "Actress: Kuramoto Sumire",
        "$mainUrl/actress/kitano-mina" to "Actress: Kitano Mina",
        "$mainUrl/actress/shinoda-yuu" to "Actress: Shinoda Yuu",
        "$mainUrl/actress/yoshine-yuria" to "Actress: Yoshine Yuria",
        "$mainUrl/actress/kashiwagi-konatsu" to "Actress: Kashiwagi Konatsu",
        "$mainUrl/actress/tachibana-mary" to "Actress: Tachibana Mary",
        "$mainUrl/actress/julia" to "Actress: Julia",
        "$mainUrl/actress/hana-himesaki" to "Actress: Hana Himesaki"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val pageUrl = buildPageUrl(request.data, page)
        val doc = app.get(pageUrl, headers = requestHeaders).document

        val isShorts = request.data.contains("/shorts")
        val items = if (isShorts) {
            doc.select("a[href^=\"/shorts/\"]")
                .mapNotNull { it.toShortResult() }
                .distinctBy { it.url }
        } else {
            doc.select("article.video-card:not(.video-card--partner)")
                .mapNotNull { it.toVideoResult() }
                .distinctBy { it.url }
        }

        val hasNext = items.isNotEmpty() && (
            doc.selectFirst("a[rel=\"next\"], a[href*=\"page=${page + 1}\"]") != null ||
                page < 50
            )

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = !isShorts
            ),
            hasNext = hasNext
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val searchUrl = "$mainUrl/search?q=$encoded"
        val doc = app.get(searchUrl, headers = requestHeaders).document

        val videos = doc.select("article.video-card:not(.video-card--partner)")
            .mapNotNull { it.toVideoResult() }
        val shorts = doc.select("a[href^=\"/shorts/\"]")
            .mapNotNull { it.toShortResult() }

        return (videos + shorts).distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val fullUrl = fixUrl(url)
        val doc = app.get(fullUrl, headers = requestHeaders).document

        val title = extractPageTitle(doc)

        val poster = doc.selectFirst("meta[property=\"og:image\"]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("video")?.attr("poster")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("img[data-front-lazy-src]")?.attr("data-front-lazy-src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }

        val plot = doc.selectFirst("meta[property=\"og:description\"]")?.attr("content")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=\"description\"]")?.attr("content")
                ?.takeIf { it.isNotBlank() }

        val tags = doc.select("a[href^=\"/category/\"], a[href^=\"/channel/\"]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val actors = doc.select("a[href^=\"/actress/\"]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val durationText = doc.selectFirst("span.video-card__details")?.text()
            ?: doc.selectFirst("meta[property=\"video:duration\"]")?.attr("content")
        val durationMinutes = parseDurationMinutes(durationText)

        val recommendations = doc.select("article.video-card:not(.video-card--partner)")
            .mapNotNull { it.toVideoResult() }
            .filter { it.url != fullUrl }
            .distinctBy { it.url }

        return newMovieLoadResponse(
            name = title,
            url = fullUrl,
            type = TvType.NSFW,
            dataUrl = fullUrl
        ) {
            this.posterUrl = fixUrlNull(poster)
            this.posterHeaders = imageHeaders
            this.plot = plot
            this.tags = tags
            this.duration = durationMinutes
            if (actors.isNotEmpty()) {
                addActors(actors)
            }
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val fullUrl = fixUrl(data)
        val response = app.get(fullUrl, headers = requestHeaders)
        val html = response.text.replace("\\/", "/").replace("\\u0026", "&")
        val doc = response.document

        val pageTitle = extractPageTitle(doc)
        val seenUrls = mutableSetOf<String>()
        val seenSubs = mutableSetOf<String>()
        var found = false

        // Strictly allow Hindi subtitles only and block English / other languages from extractors
        val hindiOnlySubtitleCallback: (SubtitleFile) -> Unit = { sub ->
            if (isHindiSubtitle(sub)) {
                val subKey = sub.url.trim()
                if (subKey.isNotEmpty() && seenSubs.add(subKey)) {
                    subtitleCallback(sub)
                }
            }
        }

        // 1. Fetch matching Hindi-only subtitles from SubtitleCat
        fetchSubtitleCatHindiSubs(pageTitle, fullUrl, seenSubs, subtitleCallback)

        // 2. Direct <video> / <source> tags
        doc.select("video source[src], video[src]").forEach { el ->
            val src = fixUrlNull(el.attr("src")) ?: return@forEach
            val label = el.attr("label").ifBlank { el.attr("data-quality") }.ifBlank { "HD" }
            if (emitDirectLink(src, label, fullUrl, seenUrls, callback)) {
                found = true
            }
        }

        // 3. Inline .m3u8 / .mp4 URLs (skip short hover previews when full stream exists)
        val mediaRegex =
            Regex("""https?://[^"'\s<>]+\.(?:m3u8|mp4)(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
        val scriptMatches = mediaRegex.findAll(html).map { it.value }.distinct().toList()
        val fullStreams = scriptMatches.filterNot { it.contains("_preview.mp4", ignoreCase = true) }
        val targets = if (fullStreams.isNotEmpty()) fullStreams else scriptMatches

        for (streamUrl in targets) {
            val label = when {
                streamUrl.contains("1080") -> "1080p"
                streamUrl.contains("720") -> "720p"
                streamUrl.contains("480") -> "480p"
                streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
                else -> "MP4"
            }
            if (emitDirectLink(streamUrl, label, fullUrl, seenUrls, callback)) {
                found = true
            }
        }

        // 4. Embedded iframes fallback (Hindi-only subtitle wrapper passed)
        doc.select("iframe[src]").forEach { iframe ->
            val iframeUrl = fixUrlNull(iframe.attr("src")) ?: return@forEach
            if (iframeUrl.contains("ads", ignoreCase = true) ||
                iframeUrl.contains("fozekikikiminu", ignoreCase = true)
            ) {
                return@forEach
            }
            if (loadExtractor(iframeUrl, fullUrl, hindiOnlySubtitleCallback, callback)) {
                found = true
            }
        }

        return found
    }

    private suspend fun fetchSubtitleCatHindiSubs(
        title: String,
        pageUrl: String,
        seenSubs: MutableSet<String>,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val spec = extractTitleMatchSpec(title, pageUrl) ?: return
        val matchedCandidates = LinkedHashMap<String, SubtitleCandidate>()

        for (query in spec.queryCandidates) {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "$SUBTITLECAT_URL/index.php?search=$encodedQuery"
            val doc = safeGetDocument(searchUrl) ?: continue

            doc.select("table.sub-table tbody tr").forEach { row ->
                val anchor = row.selectFirst("td a[href]") ?: return@forEach
                val rawHref = anchor.attr("href").trim()
                if (!isSafeSubtitleCatHref(rawHref)) return@forEach

                val rowTitle = anchor.ownText().trim()
                    .ifBlank { anchor.text().trim() }
                if (rowTitle.isBlank() || !matchesSubtitleTitle(rowTitle, spec)) return@forEach

                val detailUrl = resolveSubtitleCatUrl(rawHref, "$SUBTITLECAT_URL/") ?: return@forEach
                if (matchedCandidates.containsKey(detailUrl)) return@forEach

                val starTitle = row.selectFirst("td.sub-table__stars span[title]")
                    ?.attr("title")
                    ?.lowercase()
                    .orEmpty()
                val ratingScore = when {
                    starTitle.contains("good") -> 1
                    starTitle.contains("bad") -> -1
                    else -> 0
                }

                val metrics = row.select("td.sub-table__metric")
                val downloads = parseMetricInt(metrics.getOrNull(1))
                val languages = parseMetricInt(metrics.getOrNull(2))

                matchedCandidates[detailUrl] = SubtitleCandidate(
                    title = rowTitle,
                    url = detailUrl,
                    ratingScore = ratingScore,
                    languages = languages,
                    downloads = downloads
                )
            }

            if (matchedCandidates.size >= 5) break
        }

        if (matchedCandidates.isEmpty()) return

        val ranked = matchedCandidates.values.sortedWith(
            compareByDescending<SubtitleCandidate> { it.ratingScore }
                .thenByDescending { it.languages }
                .thenByDescending { it.downloads }
        ).take(5)

        var emittedCount = 0
        for (candidate in ranked) {
            if (emittedCount >= 3) break
            val hindiUrls = extractHindiSrtUrls(candidate.url)
            for (srtUrl in hindiUrls) {
                if (emittedCount >= 3) break
                if (!seenSubs.contains(srtUrl) && isValidHindiSrt(srtUrl, candidate.url)) {
                    seenSubs.add(srtUrl)
                    val shortTitle = candidate.title
                        .replace("(Transub.cc)", "", ignoreCase = true)
                        .trim()
                        .take(28)
                    val label = if (emittedCount == 0) {
                        "Hindi"
                    } else {
                        "Hindi ($shortTitle)"
                    }
                    subtitleCallback(newSubtitleFile(lang = label, url = srtUrl))
                    emittedCount++
                    break // one Hindi track per matching release entry
                }
            }
        }
    }

    private suspend fun extractHindiSrtUrls(detailUrl: String): List<String> {
        val found = LinkedHashSet<String>()

        try {
            val res = app.get(detailUrl, headers = subtitleCatHeaders)
            if (res.code == 200) {
                val doc = res.document
                val rawHtml = res.text.replace("\\/", "/")

                // 1. Direct anchors whose href ends in -hi.srt / _hi.srt / .hi.srt / hindi.srt
                doc.select("a[href]").forEach { anchor ->
                    val href = anchor.attr("href").trim()
                    if (href.isBlank()) return@forEach

                    val resolved = resolveSubtitleCatUrl(href, detailUrl) ?: return@forEach
                    if (NON_HINDI_URL_REGEX.containsMatchIn(resolved)) return@forEach

                    val isSrtLike = href.substringBefore("?").endsWith(".srt", ignoreCase = true) ||
                        href.substringBefore("?").endsWith(".vtt", ignoreCase = true)
                    if (!isSrtLike) return@forEach

                    val contextText = listOfNotNull(
                        anchor.text(),
                        anchor.attr("title"),
                        anchor.attr("aria-label"),
                        anchor.parent()?.text()
                    ).joinToString(" ").lowercase()

                    val hrefMatchesHindi = HINDI_SUB_URL_REGEX.containsMatchIn(resolved)
                    val labelMatchesHindi = HINDI_LABEL_REGEX.containsMatchIn(contextText) &&
                        !NON_HINDI_LABEL_REGEX.containsMatchIn(contextText)

                    if (hrefMatchesHindi || labelMatchesHindi) {
                        found.add(resolved)
                    }
                }

                // 2. Fallback regex scan in raw HTML/scripts for Hindi .srt/.vtt paths
                RAW_HINDI_SRT_REGEX.findAll(rawHtml).forEach { match ->
                    val resolved = resolveSubtitleCatUrl(match.value, detailUrl) ?: return@forEach
                    if (!NON_HINDI_URL_REGEX.containsMatchIn(resolved)) {
                        found.add(resolved)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Continue to standard -hi.srt suffix probe below
        }

        // 3. Standard SubtitleCat Hindi suffix fallback (e.g., .../ROE-607.html -> .../ROE-607-hi.srt)
        if (detailUrl.endsWith(".html", ignoreCase = true)) {
            found.add(detailUrl.dropLast(5) + "-hi.srt")
        }

        return found.take(3)
    }

    private suspend fun isValidHindiSrt(subUrl: String, referer: String): Boolean {
        return try {
            val res = app.get(
                subUrl,
                headers = subtitleCatHeaders + mapOf("Referer" to referer)
            )
            if (res.code != 200) return false
            val contentType = res.headers["Content-Type"].orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) return false

            val text = res.text
            if (!text.contains("-->")) return false
            // Verify Devanagari script so untranslated English files are skipped
            text.any { it in '\u0900'..'\u097F' }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun safeGetDocument(url: String): Document? {
        return try {
            app.get(url, headers = subtitleCatHeaders).document
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTitleMatchSpec(title: String, pageUrl: String): TitleMatchSpec? {
        val urlPath = if (pageUrl.contains("/shorts/")) {
            ""
        } else {
            pageUrl.substringAfter(mainUrl)
                .substringBefore("?")
                .replace("/", " ")
        }

        // Try structured code extraction from title first, then URL path
        for (source in listOf(title, urlPath)) {
            if (source.isBlank()) continue

            // 1. FC2 / FC2PPV (Javtiful: FC2PPV-5029783, SubtitleCat: FC2-PPV-5028739)
            FC2_REGEX.find(source)?.let { match ->
                val rawNum = match.groupValues[1]
                val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                return TitleMatchSpec(
                    queryCandidates = listOf("FC2-PPV-$rawNum", "FC2PPV-$rawNum"),
                    matchRegexes = listOf(
                        Regex("""(?i)(?<![a-z0-9])fc2[-_\s.]*(?:ppv[-_\s.]*)?0*${Regex.escape(numNoZero)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            // 2. Date-based uncensored codes (e.g., Caribbeancom 022823-001)
            DATE_CODE_REGEX.find(source)?.let { match ->
                val p1 = match.groupValues[1]
                val p2 = match.groupValues[2]
                return TitleMatchSpec(
                    queryCandidates = listOf("$p1-$p2", "${p1}_$p2"),
                    matchRegexes = listOf(
                        Regex("""(?<![0-9])${Regex.escape(p1)}[-_\s.]*${Regex.escape(p2)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            // 3. HEYZO
            HEYZO_REGEX.find(source)?.let { match ->
                val rawNum = match.groupValues[1]
                val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                return TitleMatchSpec(
                    queryCandidates = listOf("HEYZO-$rawNum", "HEYZO $rawNum"),
                    matchRegexes = listOf(
                        Regex("""(?i)(?<![a-z0-9])heyzo[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                    ),
                    fallbackTokens = emptyList()
                )
            }

            // 4. Standard hyphen/underscore codes (e.g., ROE-607, DLDSS-590, C-3003, START-046)
            HYPHEN_CODE_REGEX.findAll(source).forEach { match ->
                val prefix = match.groupValues[1].uppercase()
                val rawNum = match.groupValues[2]
                if (prefix.lowercase() !in SKIP_CODE_PREFIXES) {
                    val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                    return TitleMatchSpec(
                        queryCandidates = listOf("$prefix-$rawNum", "$prefix$rawNum"),
                        matchRegexes = listOf(
                            Regex("""(?i)(?<![a-z0-9])${Regex.escape(prefix)}[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                        ),
                        fallbackTokens = emptyList()
                    )
                }
            }

            // 5. Compact codes without hyphen (e.g., DLDSS590, STARS517)
            COMPACT_CODE_REGEX.findAll(source).forEach { match ->
                val prefix = match.groupValues[1].uppercase()
                val rawNum = match.groupValues[2]
                if (prefix.lowercase() !in SKIP_COMPACT_PREFIXES) {
                    val numNoZero = rawNum.trimStart('0').ifEmpty { "0" }
                    return TitleMatchSpec(
                        queryCandidates = listOf("$prefix-$rawNum", "$prefix$rawNum"),
                        matchRegexes = listOf(
                            Regex("""(?i)(?<![a-z0-9])${Regex.escape(prefix)}[-_\s.]*0*${Regex.escape(numNoZero)}(?!\d)""")
                        ),
                        fallbackTokens = emptyList()
                    )
                }
            }
        }

        // 6. Fallback to cleaned title tokens if no studio code was found
        val cleanedTokens = title
            .replace(Regex("""\[[^\]]*\]|\{[^}]*\}"""), " ")
            .replace(Regex("""(?i)\b(reducing\s+mosaic|ai\s+uncensored|uncensored|censored)\b"""), " ")
            .lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 && it !in TITLE_STOP_WORDS }
            .distinct()

        if (cleanedTokens.isEmpty()) return null

        val queryText = cleanedTokens.take(6).joinToString(" ")
        return TitleMatchSpec(
            queryCandidates = listOf(queryText),
            matchRegexes = emptyList(),
            fallbackTokens = cleanedTokens.take(6)
        )
    }

    private fun matchesSubtitleTitle(rowTitle: String, spec: TitleMatchSpec): Boolean {
        if (spec.matchRegexes.isNotEmpty()) {
            return spec.matchRegexes.any { it.containsMatchIn(rowTitle) }
        }
        val tokens = spec.fallbackTokens
        if (tokens.isEmpty()) return false

        val rowTokens = rowTitle.lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 2 }
            .toSet()

        if (tokens.size == 1) return tokens.first() in rowTokens
        val hitCount = tokens.count { it in rowTokens }
        return hitCount >= ((tokens.size * 3 + 4) / 5).coerceAtLeast(2) // ~60% match
    }

    private fun isSafeSubtitleCatHref(href: String): Boolean {
        val lower = href.lowercase()
        if (!lower.contains("subs/") || !lower.endsWith(".html")) return false
        return !lower.contains("%3c") &&
            !lower.contains("%3e") &&
            !lower.contains("<") &&
            !lower.contains(">") &&
            !lower.contains("\"") &&
            !lower.contains("onload") &&
            !lower.contains("javascript:") &&
            !lower.contains("script")
    }

    private fun resolveSubtitleCatUrl(rawHref: String, basePageUrl: String): String? {
        val cleaned = rawHref.trim()
            .replace("\\/", "/")
            .replace(" ", "%20")
            .replace("[", "%5B")
            .replace("]", "%5D")
            .replace("{", "%7B")
            .replace("}", "%7D")
        if (cleaned.isBlank() || cleaned.startsWith("javascript:", ignoreCase = true)) return null

        return when {
            cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "$SUBTITLECAT_URL$cleaned"
            cleaned.startsWith("subs/", ignoreCase = true) -> "$SUBTITLECAT_URL/$cleaned"
            else -> "${basePageUrl.substringBeforeLast('/')}/${cleaned.removePrefix("./")}"
        }
    }

    private fun parseMetricInt(cell: Element?): Int {
        val raw = cell?.selectFirst("span.sub-table__metric-value")?.ownText()
            ?: cell?.selectFirst("span.sub-table__metric-value")?.text()
            ?: cell?.text()
            ?: return 0
        return Regex("""\d+""").find(raw.replace(",", ""))?.value?.toIntOrNull() ?: 0
    }

    private fun isHindiSubtitle(sub: SubtitleFile): Boolean {
        val langNorm = sub.lang.trim().lowercase()
        val urlNorm = sub.url.trim().lowercase()
        if (langNorm.isBlank() || urlNorm.isBlank()) return false

        if (NON_HINDI_URL_REGEX.containsMatchIn(urlNorm)) return false
        if (langNorm in NON_HINDI_EXACT_LANGS) return false
        if (NON_HINDI_LABEL_REGEX.containsMatchIn(langNorm)) return false

        return langNorm == "hi" ||
            langNorm == "hin" ||
            langNorm == "hi-in" ||
            langNorm == "hi_in" ||
            langNorm == "hindi" ||
            langNorm.contains("हिन्दी") ||
            langNorm.contains("हिंदी") ||
            HINDI_LABEL_REGEX.containsMatchIn(langNorm)
    }

    private fun extractPageTitle(doc: Document): String {
        return doc.selectFirst("h1, meta[property=\"og:title\"]")
            ?.let { el ->
                if (el.tagName().equals("meta", ignoreCase = true)) {
                    el.attr("content")
                } else {
                    el.text()
                }
            }
            ?.trim()
            ?.ifBlank { doc.title().substringBefore("|").trim() }
            ?: "Javtiful Video"
    }

    private suspend fun emitDirectLink(
        url: String,
        label: String,
        referer: String,
        seen: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        if (!url.startsWith("http") || !seen.add(url)) return false
        val isHls = url.contains(".m3u8", ignoreCase = true)
        callback.invoke(
            newExtractorLink(
                source = name,
                name = "$name ($label)",
                url = url,
                type = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = referer
                this.quality = parseQuality(label)
                this.headers = mapOf(
                    "User-Agent" to USER_AGENT,
                    "Referer" to referer
                )
            }
        )
        return true
    }

    private fun Element.toVideoResult(): SearchResponse? {
        val anchor = selectFirst("a.video-card__thumbnail")
            ?: selectFirst("a.video-card__title")
            ?: return null

        val href = anchor.attr("href").trim()
        if (href.isBlank() || (href.startsWith("http") && !href.contains("javtiful.com"))) {
            return null
        }

        val title = selectFirst("a.video-card__title")
            ?.let { it.attr("title").ifBlank { it.text() } }
            ?.trim()
            ?.ifBlank { anchor.attr("title").trim() }
            ?: return null

        val img = selectFirst("img")
        val rawPoster = img?.attr("data-front-lazy-src")
            ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("data-src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }

        val qualityText = selectFirst("span.video-card__details strong")?.text()?.trim()

        return newMovieSearchResponse(
            name = title,
            url = fixUrl(href),
            type = TvType.NSFW
        ) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = imageHeaders
            this.quality = parseSearchQuality(qualityText)
        }
    }

    private fun Element.toShortResult(): SearchResponse? {
        val href = attr("href").trim()
        if (href.isBlank() || !href.startsWith("/shorts/")) return null

        val title = attr("aria-label").trim()
            .ifBlank { selectFirst("img")?.attr("alt")?.trim().orEmpty() }
            .ifBlank { return null }

        val img = selectFirst("img")
        val rawPoster = img?.attr("data-front-lazy-src")
            ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("data-src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }
            ?: img?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.contains("placeholder") }

        return newMovieSearchResponse(
            name = title,
            url = fixUrl(href),
            type = TvType.NSFW
        ) {
            this.posterUrl = fixUrlNull(rawPoster)
            this.posterHeaders = imageHeaders
        }
    }

    private fun buildPageUrl(baseUrl: String, page: Int): String {
        if (page <= 1) return baseUrl
        return if (baseUrl.contains("?")) "$baseUrl&page=$page" else "$baseUrl?page=$page"
    }

    private fun parseSearchQuality(raw: String?): SearchQuality? {
        val q = raw?.uppercase().orEmpty()
        return when {
            q.contains("4K") || q.contains("2160") || q.contains("FHD") ||
                q.contains("1080") || q.contains("HD") || q.contains("720") -> SearchQuality.HD
            q.contains("SD") || q.contains("480") -> SearchQuality.SD
            else -> null
        }
    }

    private fun parseQuality(raw: String?): Int {
        val q = raw?.uppercase().orEmpty()
        return when {
            q.contains("4K") || q.contains("2160") -> Qualities.P2160.value
            q.contains("FHD") || q.contains("1080") -> Qualities.P1080.value
            q.contains("HD") || q.contains("720") -> Qualities.P720.value
            q.contains("480") || q.contains("SD") -> Qualities.P480.value
            q.contains("360") -> Qualities.P360.value
            else -> Qualities.Unknown.value
        }
    }

    private fun parseDurationMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?""").find(raw)
        if (match != null) {
            val first = match.groupValues[1].toIntOrNull() ?: return null
            val second = match.groupValues[2].toIntOrNull() ?: return null
            val third = match.groupValues[3]
            return if (third.isNotEmpty()) first * 60 + second else first
        }
        val seconds = raw.trim().toIntOrNull()
        return if (seconds != null && seconds > 0) seconds / 60 else null
    }
}
