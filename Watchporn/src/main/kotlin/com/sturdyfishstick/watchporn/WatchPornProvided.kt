package com.sturdyfishstick.watchporn

import com.lagradost.api.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.utils.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

class WatchPorn : MainAPI() {
    override var mainUrl = "https://watchporn.to"
    override var name = "WatchPorn"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    private val subtitleCatUrl = "https://www.subtitlecat.com"

    private val stopWords = setOf(
        "the", "a", "an", "of", "in", "on", "to", "for", "and", "or",
        "is", "it", "at", "by", "with", "from", "this", "that", "as",
        "my", "your", "her", "his", "our", "e"
    )

    private val noiseWords = setOf(
        "hd", "4k", "8k", "uhd", "fhd", "1080p", "1440p", "720p", "540p", "2160p", "480p", "360p", "240p",
        "full", "video", "videos", "porn", "porno", "free", "freeporn", "online", "watch",
        "movie", "scene", "scenes", "mp4", "mkv", "avi", "wmv", "x264", "x265",
        "h264", "h265", "hevc", "aac", "web", "webrip", "webdl", "dl", "rip",
        "eng", "english", "sub", "subs", "subtitle", "subtitles", "srt", "vtt",
        "orig", "original", "new", "com", "net", "org", "www", "xxx", "rq",
        "gratis", "guarda", "di", "kostenloses", "vollstandiges", "penuh", "secara", "percuma",
        "official", "remastered", "hqporner", "pornhub", "eporner", "spankbang", "daftsex",
        "speedporn", "xfans", "vidmo", "ghostfreakxx"
    )

    // Studio key -> Subtitle Cat search queries & title aliases
    private val studioAliases = mapOf(
        "primalfetish" to listOf("primal fetish", "primalfetish"),
        "brazzersexxtra" to listOf("brazzers", "brazzer", "brazzers exxtra", "brazzers extra", "brazzersexxtra", "zzseries"),
        "brazzers" to listOf("brazzers", "brazzer", "brazzers exxtra", "brazzers extra"),
        "julesjordan" to listOf("jules jordan", "julesjordan"),
        "tabooheat" to listOf("taboo heat", "tabooheat"),
        "outofthefamily" to listOf("out of the family", "outofthefamily"),
        "missax" to listOf("missx", "missax", "miss x"),
        "blackedraw" to listOf("blacked raw", "blackedraw", "blacked"),
        "vixen" to listOf("vixen"),
        "rkprime" to listOf("rk prime", "rkprime"),
        "puretaboo" to listOf("pure taboo", "puretaboo"),
        "deeper" to listOf("deeper"),
        "tushy" to listOf("tushy"),
        "blacked" to listOf("blacked"),
        "bangbus" to listOf("bangbus", "bang bus")
    )

    // Exact studio query terms sent to Subtitle Cat (&show=1000)
    private val studioSearchTerms = mapOf(
        "primalfetish" to listOf("Primal Fetish", "PrimalFetish"),
        "brazzersexxtra" to listOf("Brazzers"),
        "brazzers" to listOf("Brazzers"),
        "julesjordan" to listOf("Jules Jordan", "JulesJordan"),
        "tabooheat" to listOf("Taboo Heat"),
        "outofthefamily" to listOf("Out Of The Family"),
        "missax" to listOf("Missx", "MissaX"),
        "blackedraw" to listOf("Blacked Raw", "Blacked"),
        "vixen" to listOf("Vixen"),
        "rkprime" to listOf("RK Prime"),
        "puretaboo" to listOf("Pure Taboo"),
        "deeper" to listOf("Deeper"),
        "tushy" to listOf("Tushy"),
        "blacked" to listOf("Blacked"),
        "bangbus" to listOf("BangBus", "Bang Bus")
    )

    // Strictly brand-only tokens (avoid stripping normal scene words like "family", "taboo", "heat", "pure", "raw")
    private val brandOnlyTokens = setOf(
        "brazzer", "brazzersexxtra", "exxtra", "zzseries",
        "missax", "missx", "primalfetish", "julesjordan",
        "tabooheat", "outofthefamily", "rkprime", "puretaboo",
        "bangbus", "blackedraw", "vixen", "tushy", "blacked"
    )

    private val trailingLangRegex = Regex(
        """(?:[-_.]\s*(?:en-id|pt-br|zh-cn|zh-tw|es-419|it-pt-br|eng|en|id|tr|ru|sq|bs|fr|de|es|pl|pt|hi|ur|ar|ja|ko)|\.it(?:-pt-br)?|\s+-(?:en|tr|ru|id|sq|bs|es|fr|de|pl|pt))+$""",
        RegexOption.IGNORE_CASE
    )

    // Explicit non-Hindi subtitle language codes to reject
    private val nonHindiLangCodes = setOf(
        "en", "eng", "ur", "bn", "ta", "te", "mr", "gu", "pa", "ml", "kn", "or",
        "si", "ne", "ar", "es", "es-419", "fr", "de", "it", "pt", "pt-br", "ru",
        "ja", "ko", "zh-cn", "zh-tw", "id", "ms", "tr", "vi", "th", "nl", "pl",
        "uk", "fa", "he", "iw", "tl", "sv", "no", "da", "fi", "el", "cs", "ro",
        "hu", "sq", "bs", "hr", "sr", "sr-me", "sl", "sk", "bg", "ca", "et", "lv",
        "lt", "is", "ga", "cy", "eu", "gl", "af", "sw", "zu", "xh"
    )

    private data class SubCatRow(
        val title: String,
        val pageUrl: String,
        val translatedFrom: String?,
        val ratingTitle: String?,
        val sizeBytes: Long,
        val downloads: Int,
        val languages: Int
    )

    private data class SubCatMatch(
        val row: SubCatRow,
        val score: Double,
        val isActorFallback: Boolean
    )

    override val mainPage = mainPageOf(
        "${mainUrl}/top-rated/" to "Top Rated",
        "${mainUrl}/most-popular/" to "Most Popular",
        "${mainUrl}/categories/primalfetish/" to "PrimalFetish",
        "${mainUrl}/categories/brazzersexxtra/" to "BrazzersExxtra",
        "${mainUrl}/categories/julesjordan/" to "JulesJordan",
        "${mainUrl}/categories/tabooheat/" to "TabooHeat",
        "${mainUrl}/categories/outofthefamily/" to "OutOfTheFamily",
        "${mainUrl}/categories/missax/" to "MissaX",
        "${mainUrl}/categories/blackedraw/" to "BlackedRaw",
        "${mainUrl}/categories/vixen/" to "Vixen",
        "${mainUrl}/categories/rkprime/" to "RKPrime",
        "${mainUrl}/categories/puretaboo/" to "PureTaboo",
        "${mainUrl}/categories/deeper/" to "Deeper",
        "${mainUrl}/categories/tushy/" to "Tushy",
        "${mainUrl}/categories/blacked/" to "Blacked",
        "${mainUrl}/categories/bangbus/" to "BangBus"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) request.data else "${request.data}$page/"
        val document = app.get(url).document
        val home = document.select("div.wp-card").mapNotNull { it.toMainPageResult() }

        return newHomePageResponse(
            list = listOf(
                HomePageList(
                    name = request.name,
                    list = home,
                    isHorizontalImages = true
                )
            )
        )
    }

    private fun Element.toMainPageResult(): SearchResponse? {
        val title = this.selectFirst("a.wp-card__link")?.attr("title")?.trim()?.ifEmpty { null } ?: return null
        val href = fixUrlNull(this.selectFirst("a.wp-card__link")?.attr("href")) ?: return null
        val posterUrl = fixUrlNull(
            this.selectFirst("img.thumb")?.attr("data-webp")?.ifEmpty { null }
                ?: this.selectFirst("img.thumb")?.attr("src")
        )
        val rating = this.selectFirst("span.wp-r")?.text()?.replace("%", "")?.trim()

        return newMovieSearchResponse(title, "$href|$posterUrl", TvType.NSFW) {
            this.posterUrl = posterUrl
            this.score = Score.from100(rating)
        }
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        val url = "${mainUrl}/search/?q=$query&from_videos=$page"
        val document = app.get(url).document

        val aramaCevap = document.select("div.wp-card").mapNotNull { it.toMainPageResult() }
        val totalPages = document.selectFirst("form.wp-pag__go")?.attr("data-total")?.toIntOrNull()
        val hasNext = totalPages != null && page < totalPages

        return newSearchResponseList(aramaCevap, hasNext)
    }

    override suspend fun quickSearch(query: String): List<SearchResponse>? = search(query, 1).items

    override suspend fun load(data: String): LoadResponse? {
        val (url, storedPoster) = data.split("|").let {
            it[0] to it.getOrNull(1)
        }

        val response = app.get(url)
        val document = response.document
        val cookies = response.cookies.toString()

        val title = document.selectFirst("h1.wp-vi__title")?.text()?.trim()?.ifEmpty { null } ?: return null
        val poster = storedPoster ?: document.selectFirst("meta[property=og:image]")?.attr("content")

        val tags = document.select("div.wp-chips a, div.wp-tags a").map { it.text().trim() }
        val actors = document.select("div.wp-castrow a.wp-cast span.wp-cast__n").map { Actor(it.text().trim()) }

        val durationText = document.select("div.wp-vmeta span")
            .map { it.text().trim() }
            .firstOrNull { it.matches(Regex("\\d+:\\d+")) }
        val parts = durationText?.split(":")?.mapNotNull { it.toIntOrNull() }
        val totalMinutes = when (parts?.size) {
            3 -> (parts[0] * 60) + parts[1]
            2 -> parts[0]
            else -> null
        }

        val recommendations = document.select("div.related-videos div.wp-card").mapNotNull {
            it.toMainPageResult()
        }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.posterHeaders = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Referer" to "$mainUrl/",
                "Cookie" to cookies
            )
            this.tags = tags
            this.duration = totalMinutes
            this.recommendations = recommendations
            addActors(actors)

            Log.d(name, "Loaded Video: $title")
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val response = app.get(data)
        val pageHtml = response.text
        val cookies = response.cookies

        // Emit embedded subtitles only when they are Hindi (block English & other languages)
        val subRegex = Regex("""file:\s*"([^"]+\.(?:vtt|srt))"""")
        subRegex.findAll(pageHtml).forEach { match ->
            val subUrl = fixUrlNull(match.groupValues[1]) ?: return@forEach
            val blockStart = pageHtml.lastIndexOf('{', match.range.first).takeIf { it >= 0 }
                ?: maxOf(0, match.range.first - 60)
            val blockEnd = pageHtml.indexOf('}', match.range.last).takeIf { it >= 0 }?.plus(1)
                ?: minOf(pageHtml.length, match.range.last + 60)
            val trackBlock = pageHtml.substring(blockStart, blockEnd)

            if (isHindiEmbeddedTrack(subUrl, trackBlock)) {
                subtitleCallback.invoke(SubtitleFile("Hindi", subUrl))
            }
        }

        // Fetch Hindi-only matching subtitles from Subtitle Cat across title, actor & studio patterns
        val pageDoc = Jsoup.parse(pageHtml)
        val videoTitle = pageDoc.selectFirst("h1.wp-vi__title")?.text()?.trim()?.ifEmpty { null }
            ?: pageDoc.selectFirst("meta[property=og:title]")?.attr("content")
                ?.replace(Regex("""\s*[-|–]\s*WatchPorn.*$""", RegexOption.IGNORE_CASE), "")
                ?.trim()?.ifEmpty { null }
        val tags = pageDoc.select("div.wp-chips a, div.wp-tags a").map { it.text().trim() }
        val actors = pageDoc.select("div.wp-castrow a.wp-cast span.wp-cast__n").map { it.text().trim() }

        if (videoTitle != null) {
            fetchSubtitleCatSubtitles(videoTitle, tags, actors, data, subtitleCallback)
        }

        return KtPlayerExtractor.getLinks(
            sourceName = name,
            mainUrl = mainUrl,
            pageUrl = data,
            pageHtml = pageHtml,
            cookieHeaders = cookies,
            callback = callback
        )
    }

    private suspend fun fetchSubtitleCatSubtitles(
        videoTitle: String,
        tags: List<String>,
        actors: List<String>,
        pageUrl: String,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val studioKeys = detectStudioKeys(videoTitle, tags, pageUrl)
        val titleVariants = extractTitleVariants(videoTitle)
        if (titleVariants.isEmpty() && actors.isEmpty()) return

        val searchQueries = buildSearchQueries(titleVariants, actors, studioKeys)
        val subHeaders = mapOf("Referer" to "$subtitleCatUrl/")
        val candidateRows = linkedMapOf<String, SubCatRow>()
        var hasStrongDirectMatch = false

        for (query in searchQueries) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                // show=1000 mirrors Subtitle Cat's "Load More" link so studio/actor listings aren't truncated
                val searchUrl = "$subtitleCatUrl/index.php?search=$encodedQuery&show=1000"
                val searchDoc = app.get(searchUrl, headers = subHeaders).document
                val rows = searchDoc.select("table.sub-table tbody tr")

                for (row in rows) {
                    val parsed = parseSearchRow(row, searchUrl) ?: continue
                    if (parsed.pageUrl !in candidateRows) {
                        candidateRows[parsed.pageUrl] = parsed
                    }
                    if (!hasStrongDirectMatch) {
                        val quickScore = scoreCandidate(parsed, titleVariants, actors, studioKeys)
                        if (quickScore != null && !quickScore.isActorFallback &&
                            quickScore.score >= 1.25 &&
                            (parsed.sizeBytes == 0L || parsed.sizeBytes >= 1000L) &&
                            (parsed.languages > 0 || parsed.translatedFrom.equals("Hindi", ignoreCase = true))
                        ) {
                            hasStrongDirectMatch = true
                        }
                    }
                }

                // Stop extra network calls once we already have a strong translated/Hindi direct match
                if (hasStrongDirectMatch) break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(name, "SubtitleCat search error ($query): ${e.message}")
            }
        }

        val scored = candidateRows.values.mapNotNull { row ->
            scoreCandidate(row, titleVariants, actors, studioKeys)
        }

        // Prefer real title matches; allow actor+studio fallback only when no title match exists
        val directMatches = scored.filter { !it.isActorFallback }
        val pool = if (directMatches.isNotEmpty()) directMatches else scored

        // Check up to 5 distinct top matches so we skip pages that don't have a Hindi file yet
        val topMatches = pool
            .sortedByDescending { it.score }
            .distinctBy { normalizeText(cleanCandidateNoise(it.row.title)) }
            .take(5)

        val seenSubUrls = mutableSetOf<String>()
        val foundSubs = mutableListOf<Triple<Int, String, String>>()

        for (match in topMatches) {
            try {
                val detailDoc = app.get(match.row.pageUrl, headers = subHeaders).document
                val subLinks = detailDoc.select("a[href]").filter { link ->
                    val cleanHref = link.attr("href").trim()
                        .substringBefore("?")
                        .substringBefore("#")
                        .lowercase(Locale.ROOT)
                    cleanHref.endsWith(".srt") || cleanHref.endsWith(".vtt")
                }

                for (link in subLinks) {
                    val rawSubHref = link.attr("href").trim()
                    val subUrl = resolveSubtitleCatUrl(match.row.pageUrl, rawSubHref).replace(" ", "%20")
                    if (subUrl in seenSubUrls) continue

                    // Strictly allow Hindi subtitles only
                    if (!isHindiSubtitleCatLink(subUrl, link, match.row.translatedFrom)) continue

                    seenSubUrls.add(subUrl)
                    val label = if (match.isActorFallback) "SubtitleCat (Hindi) [Actor]" else "SubtitleCat (Hindi)"
                    val priority = when {
                        match.row.translatedFrom.equals("Hindi", ignoreCase = true) -> 0
                        !match.isActorFallback -> 1
                        else -> 2
                    }
                    foundSubs.add(Triple(priority, label, subUrl))
                }

                if (foundSubs.size >= 3) break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(name, "SubtitleCat detail error (${match.row.pageUrl}): ${e.message}")
            }
        }

        foundSubs.sortedBy { it.first }.forEach { (_, label, subUrl) ->
            subtitleCallback.invoke(SubtitleFile(label, subUrl))
        }

        Log.d(
            name,
            "SubtitleCat Hindi queries=${searchQueries.size}, pool=${candidateRows.size}, checked=${topMatches.size}, hindiSubs=${foundSubs.size} for '$videoTitle'"
        )
    }

    private fun isHindiEmbeddedTrack(subUrl: String, trackBlock: String): Boolean {
        val labelValues = Regex("""(?:label|srclang|lang)\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .findAll(trackBlock)
            .map { it.groupValues[1].trim() }
            .toList()

        if (labelValues.isNotEmpty()) {
            return labelValues.any { value ->
                val low = value.lowercase(Locale.ROOT)
                low == "hi" || low == "hi-in" || low == "hin" ||
                    low.contains("hindi") || value.contains("हिन्दी") || value.contains("हिंदी")
            }
        }

        val rawFileName = subUrl.substringBefore("?").substringBefore("#").substringAfterLast("/")
        val fileName = safeUrlDecode(rawFileName.replace("+", "%2B"))
        val codeMatch = Regex(
            """(?:^|[-_.\s(\[])(pt-br|zh-cn|zh-tw|es-419|sr-me|hi-in|hindi|hin|[a-z]{2,3})(?:[)\]]|\s)*\.(?:srt|vtt)$""",
            RegexOption.IGNORE_CASE
        ).find(fileName)
        val rawCode = codeMatch?.groupValues?.get(1)
        val code = rawCode?.lowercase(Locale.ROOT)

        return when (code) {
            "hindi", "hin", "hi-in" -> true
            "hi" -> rawCode == "hi"
            else -> false
        }
    }

    private fun isHindiSubtitleCatLink(
        subUrl: String,
        link: Element,
        translatedFrom: String?
    ): Boolean {
        val rawFileName = subUrl.substringBefore("?").substringBefore("#").substringAfterLast("/")
        val fileName = safeUrlDecode(rawFileName.replace("+", "%2B"))

        val attrLang = listOf(link.attr("hreflang"), link.attr("data-lang"))
            .firstOrNull { it.isNotBlank() }?.trim()?.lowercase(Locale.ROOT)
        if (attrLang != null && attrLang !in setOf("hi", "hi-in", "hin", "hindi")) {
            return false
        }

        val linkText = link.text().trim()
        val parentText = link.parent()?.text()?.trim()?.takeIf { it.length <= 80 }.orEmpty()
        val combinedMeta = listOf(linkText, link.attr("title"), link.attr("aria-label"), parentText)
            .joinToString(" ")
            .replace(Regex("""translated\s+from\s+[a-z]+""", RegexOption.IGNORE_CASE), " ")
            .trim()
        val hasHindiLabel = Regex("""\bhindi\b|हिन्दी|हिंदी""", RegexOption.IGNORE_CASE)
            .containsMatchIn(combinedMeta)

        // Match compound codes (pt-br, hi-in, etc.) or final trailing code right before .srt/.vtt
        // so filenames like "...-en-hi.srt" resolve to "hi" and "...-hi-en.srt" resolve to "en"
        val codeMatch = Regex(
            """(?:^|[-_.\s(\[])(pt-br|zh-cn|zh-tw|es-419|sr-me|hi-in|orig|original|hindi|hin|[a-z]{2,3})(?:[)\]]|\s)*\.(?:srt|vtt)$""",
            RegexOption.IGNORE_CASE
        ).find(fileName)
        val rawCode = codeMatch?.groupValues?.get(1)
        val code = rawCode?.lowercase(Locale.ROOT)

        // Accept original file only when the source language itself is Hindi
        if (code == "orig" || code == "original") {
            return translatedFrom.equals("Hindi", ignoreCase = true)
        }

        // Reject explicit non-Hindi language codes (e.g. -en, -es, -pt-BR, -id, -tr, -ur)
        if (code != null && code in nonHindiLangCodes) {
            return false
        }

        // Explicit Hindi HTML attribute or Hindi link label
        if (attrLang in setOf("hi", "hi-in", "hin", "hindi") || hasHindiLabel) {
            return true
        }

        // Accept lowercase "-hi.srt" / "-hi-in.srt" / "-hin.srt" / "-hindi.srt"
        // (avoids mistaking capitalized ".Hi.srt" Hearing-Impaired English files for Hindi)
        return when (code) {
            "hin", "hindi", "hi-in" -> true
            "hi" -> rawCode == "hi"
            else -> false
        }
    }

    private fun safeUrlDecode(text: String): String {
        return runCatching { URLDecoder.decode(text, "UTF-8") }.getOrDefault(text)
    }

    private fun parseSearchRow(row: Element, searchUrl: String): SubCatRow? {
        val td = row.selectFirst("td") ?: return null
        val anchor = td.selectFirst("a[href]") ?: return null
        val rawHref = anchor.attr("href").trim()

        // Keep only valid subtitle detail pages (filter malformed/injected rows)
        if (rawHref.isBlank() ||
            !rawHref.contains("subs/", ignoreCase = true) ||
            !rawHref.endsWith(".html", ignoreCase = true) ||
            rawHref.contains("onload=", ignoreCase = true)
        ) return null

        val candidateTitle = anchor.text().trim()
        if (candidateTitle.isBlank()) return null

        val translatedFrom = Regex("""\(translated from ([^)]+)\)""", RegexOption.IGNORE_CASE)
            .find(td.text())?.groupValues?.get(1)?.trim()
        val ratingTitle = row.selectFirst("td.sub-table__stars span[title]")?.attr("title")

        var sizeBytes = 0L
        var downloads = 0
        var languages = 0
        row.select("td.sub-table__metric").forEach { cell ->
            val label = cell.selectFirst("span.sub-table__metric-label")?.text()?.lowercase(Locale.ROOT).orEmpty()
            val valueText = cell.selectFirst("span.sub-table__metric-value")?.text().orEmpty()
            when {
                label.contains("size") -> sizeBytes = parseSizeBytes(valueText)
                label.contains("download") -> downloads = Regex("""\d+""").find(valueText)?.value?.toIntOrNull() ?: 0
                label.contains("language") -> languages = Regex("""\d+""").find(valueText)?.value?.toIntOrNull() ?: 0
            }
        }

        // Skip clearly broken/empty subtitle files (e.g. 90 B, 122 B)
        if (sizeBytes in 1L..149L) return null

        val pageUrl = resolveSubtitleCatUrl(searchUrl, rawHref)
        return SubCatRow(candidateTitle, pageUrl, translatedFrom, ratingTitle, sizeBytes, downloads, languages)
    }

    private fun parseSizeBytes(raw: String): Long {
        val m = Regex("""([\d.]+)\s*(b|kb|mb|gb)\b""", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return 0L
        val num = m.groupValues[1].toDoubleOrNull() ?: return 0L
        return when (m.groupValues[2].lowercase(Locale.ROOT)) {
            "gb" -> (num * 1024 * 1024 * 1024).toLong()
            "mb" -> (num * 1024 * 1024).toLong()
            "kb" -> (num * 1024).toLong()
            else -> num.toLong()
        }
    }

    private fun detectStudioKeys(videoTitle: String, tags: List<String>, pageUrl: String): Set<String> {
        val keys = linkedSetOf<String>()
        val tagNorms = tags.map { normalizeText(it).replace(" ", "") }
        val urlNorm = pageUrl.lowercase(Locale.ROOT)
        val titleNorm = normalizeText(videoTitle)

        for ((key, aliases) in studioAliases) {
            val hitInTag = tagNorms.any { it == key }
            val hitInUrl = urlNorm.contains("/categories/$key") || urlNorm.contains("/$key/")
            val hitInTitle = aliases.any { alias ->
                Regex("""\b${Regex.escape(alias)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(titleNorm)
            }
            if (hitInTag || hitInUrl || hitInTitle) {
                keys.add(key)
            }
        }
        return keys
    }

    private fun extractTitleVariants(rawTitle: String): List<String> {
        val variants = mutableListOf<String>()
        val cleanedFull = normalizeText(cleanCandidateNoise(rawTitle))
        if (cleanedFull.isNotBlank()) variants.add(cleanedFull)

        // If title has separators (e.g. "Brazzers - Actor - Scene Title"), add segment after first and last separator
        val sepRegex = Regex("""\s[-–—:|]\s""")
        val parts = rawTitle.split(sepRegex).map { normalizeText(cleanCandidateNoise(it)) }.filter { it.isNotBlank() }
        if (parts.size >= 2) {
            val afterFirst = normalizeText(cleanCandidateNoise(rawTitle.substringAfter(sepRegex.find(rawTitle)?.value ?: "")))
            if (coreTokens(afterFirst).size >= 2 && afterFirst !in variants) {
                variants.add(afterFirst)
            }
            val lastPart = parts.last()
            if (coreTokens(lastPart).size >= 2 && lastPart !in variants) {
                variants.add(lastPart)
            }
        }

        // Strip standalone brand words from full title if core tokens remain
        val withoutBrand = cleanedFull.split(" ")
            .filter { it.isNotBlank() && tokenStem(it) !in brandOnlyTokens }
            .joinToString(" ")
        if (coreTokens(withoutBrand).isNotEmpty() && withoutBrand !in variants) {
            variants.add(withoutBrand)
        }

        return variants
    }

    private fun buildSearchQueries(
        titleVariants: List<String>,
        actors: List<String>,
        studioKeys: Set<String>
    ): List<String> {
        val queries = linkedSetOf<String>()

        // 1. Most specific cleaned title variant (capped to 8 words for better Subtitle Cat hits)
        titleVariants.firstOrNull()?.let { first ->
            val words = first.split(" ").filter { it.isNotBlank() }
            queries.add(words.take(8).joinToString(" "))
        }

        // 2. Trailing scene segment (if title had "Studio - Actor - Scene Title")
        titleVariants.getOrNull(1)?.let { second ->
            val words = second.split(" ").filter { it.isNotBlank() }
            if (words.size in 2..8) queries.add(words.joinToString(" "))
        }

        // 3. Primary actor name (catches titles like "Evelyn Claire Missx" or "Brazzers - Sybil Stallone - ...")
        actors.firstOrNull()?.let { actor ->
            val actorClean = normalizeText(actor)
            if (actorClean.length >= 3) queries.add(actorClean)
        }

        // 4. Studio alias(es) with &show=1000 (e.g. "Brazzers", "Missx", "MissaX", "Pure Taboo")
        for (key in studioKeys) {
            val terms = studioSearchTerms[key] ?: continue
            for (term in terms) {
                queries.add(term)
            }
        }

        // 5. Fallback shortened core title (first 4 words)
        titleVariants.lastOrNull()?.let { v ->
            val words = v.split(" ").filter { it.isNotBlank() }
            if (words.size > 4) queries.add(words.take(4).joinToString(" "))
        }

        return queries.filter { it.isNotBlank() }.take(5)
    }

    private fun stripDiacritics(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
        return Regex("""\p{InCombiningDiacriticalMarks}+""").replace(normalized, "")
    }

    private fun cleanCandidateNoise(text: String): String {
        var s = stripDiacritics(text)
        // Remove promo/spam suffixes after star emoji (German/Malay/English uploaders)
        s = s.replace(Regex("""[⭐★].*$"""), " ")
        // Remove known site tags & YouTube wrapper filenames
        s = s.replace(
            Regex("""\b(?:hqporner|pornhub|eporner|spankbang|daftsex|speedporn|xfans|ghostfreakxx|brazzers\.lol|vidmo_org|vidmo)\b(?:\.com|\.net|\.org)?""", RegexOption.IGNORE_CASE),
            " "
        )
        s = s.replace(Regex("""ytdown\.com[_\s-]*youtube[_\s-]*media[_\s-]*[a-z0-9_-]{6,15}""", RegexOption.IGNORE_CASE), " ")
        // Remove trailing hex hashes ("--9fa23e") and duplicate counters ("(1)")
        s = s.replace(Regex("""--[a-f0-9]{5,10}$""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\(\s*\d+\s*\)$"""), " ")
        // Remove truncated date suffixes like "(25", "(26-tr"
        s = s.replace(Regex("""\([-_.\d]{1,6}(?:-[a-z]{2}(?:-[a-z]{2})?)?$""", RegexOption.IGNORE_CASE), " ")
        // Remove trailing language codes ("-en", "-en-id", "-pt-BR", "-tr", "-sq", "-bs", ".IT", ".IT-pt-BR", ".ru", ".en")
        s = s.replace(trailingLangRegex, " ")
        // Remove tag dumps in parentheses with 2+ commas
        s = s.replace(Regex("""\([^)]*,[^)]*,[^)]*\)"""), " ")
        // Remove dates (27.08.2024, 25.01.2020, 26.10.30, 11.27.2026, 25-06-2025)
        s = s.replace(Regex("""\b\d{1,4}[./-]\d{1,2}[./-]\d{1,4}\b"""), " ")
        // Remove bracketed VK / uploader IDs & random alphanumeric codes
        s = s.replace(Regex("""\[[-_\d]+\]"""), " ")
        s = s.replace(Regex("""\[(?=[a-z0-9]*\d)(?=[a-z0-9]*[a-z])[a-z0-9_-]{6,}\]""", RegexOption.IGNORE_CASE), " ")
        // Remove years & resolutions (including truncated "1280x7" and "(240)")
        s = s.replace(Regex("""\((?:19|20)\d{2}\)"""), " ")
        s = s.replace(Regex("""\(\s*(?:240|360|480|540|720|1080|1440|2160)p?\s*\)""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\b\d{3,4}x\d{1,4}\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\b(?:240|360|480|540|720|854|1080|1440|2160)p?\b""", RegexOption.IGNORE_CASE), " ")
        // Remove common localized spam/uploader phrases
        s = s.replace(Regex("""\bvideos[\s_]+porno[\s_]+gratis\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bkostenloses[\s_]+vollstandiges[\s_]+video\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bvideo[\s_]+penuh[\s_]+secara[\s_]+percuma\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bfree[\s_]+full[\s_]+video\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bnewporn(?:19|20)\d{2}\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bvideo\s+with\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bofficial\b""", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("""\bremastered\b""", RegexOption.IGNORE_CASE), " ")
        return s.trim()
    }

    private fun normalizeText(text: String): String {
        return stripDiacritics(text)
            .lowercase(Locale.ROOT)
            // Unify possessives ("Adira's" and "Adira s" both normalize cleanly to "adira")
            .replace(Regex("""['’`]s\b"""), "")
            .replace(Regex("""['’`]"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .replace(Regex("""\bs\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun tokenStem(token: String): String {
        return if (token.length >= 4 && token.endsWith("s") && !token.endsWith("ss")) {
            token.dropLast(1)
        } else {
            token
        }
    }

    private fun meaningfulTokens(text: String): Set<String> {
        val rawTokens = normalizeText(text).split(" ").filter { it.isNotBlank() }
        val filtered = rawTokens.filter { token ->
            val isNumber = token.all { it.isDigit() }
            val isYear = isNumber && token.length == 4 && (token.startsWith("19") || token.startsWith("20"))
            !isYear && (isNumber || (token.length >= 2 && token !in stopWords && token !in noiseWords))
        }.map { tokenStem(it) }.toSet()

        return if (filtered.isNotEmpty()) filtered else rawTokens.filter { it.length >= 2 }.map { tokenStem(it) }.toSet()
    }

    private fun coreTokens(text: String): Set<String> {
        val all = meaningfulTokens(text)
        val withoutBrand = all.filter { it !in brandOnlyTokens }.toSet()
        return if (withoutBrand.isNotEmpty()) withoutBrand else all
    }

    private fun extractNumberTags(text: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val norm = stripDiacritics(text).replace("_", " ").replace("=", " ")
        Regex("""\b(part|pt|ep|episode|vol|volume|parodies|parody|season|s)\s*\.?\s*(\d{1,3})\b""", RegexOption.IGNORE_CASE)
            .findAll(norm).forEach { m ->
                val key = when (m.groupValues[1].lowercase(Locale.ROOT)) {
                    "pt", "part" -> "part"
                    "ep", "episode" -> "ep"
                    "vol", "volume" -> "vol"
                    "parody", "parodies" -> "parody"
                    "s", "season" -> "season"
                    else -> m.groupValues[1].lowercase(Locale.ROOT)
                }
                result[key] = m.groupValues[2].trimStart('0').ifEmpty { "0" }
            }
        return result
    }

    private fun scoreCandidate(
        row: SubCatRow,
        watchPornVariants: List<String>,
        actors: List<String>,
        studioKeys: Set<String>
    ): SubCatMatch? {
        val cleanedCandidate = cleanCandidateNoise(row.title)
        val candidateNorm = normalizeText(cleanedCandidate)
        val candidateCoreTokens = coreTokens(cleanedCandidate)
        if (candidateNorm.isBlank()) return null

        val candidateNumberTags = extractNumberTags(row.title)

        // Check if Subtitle Cat title matches any detected WatchPorn studio/alias
        val candidateHasStudio = studioKeys.any { key ->
            val aliases = studioAliases[key].orEmpty()
            aliases.any { alias ->
                Regex("""\b${Regex.escape(alias)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(candidateNorm)
            }
        }

        // Check actor match(es)
        val matchedActorTokens = mutableSetOf<String>()
        val actorMatched = actors.any { actor ->
            val actorNorm = normalizeText(actor)
            val aTokens = meaningfulTokens(actor)
            val hit = actorNorm.length >= 3 && candidateNorm.contains(actorNorm)
            if (hit) matchedActorTokens.addAll(aTokens)
            hit
        }

        var bestTitleScore = 0.0

        for (variant in watchPornVariants) {
            val targetNumberTags = extractNumberTags(variant)
            // Reject conflicting sequel/episode/parody numbers (e.g. Parodies 8 vs 7, Ep. 1 vs Ep. 2)
            val numberConflict = targetNumberTags.any { (k, v) ->
                val cv = candidateNumberTags[k]
                cv != null && cv != v
            }
            if (numberConflict) continue

            val targetNorm = normalizeText(variant)
            val targetTokens = coreTokens(variant)
            if (targetTokens.isEmpty() || candidateCoreTokens.isEmpty()) continue

            val commonCount = targetTokens.intersect(candidateCoreTokens).size
            if (commonCount == 0) continue

            val recall = commonCount.toDouble() / targetTokens.size
            val precision = commonCount.toDouble() / candidateCoreTokens.size
            val phraseMatch = targetNorm.length >= 4 &&
                Regex("""\b${Regex.escape(targetNorm)}\b""").containsMatchIn(candidateNorm)

            val accepted = when (targetTokens.size) {
                1 -> commonCount == 1 && (actorMatched || candidateHasStudio || candidateCoreTokens.size <= 3)
                2 -> commonCount == 2 || (commonCount == 1 && actorMatched && candidateHasStudio)
                else -> (recall >= 0.65 && commonCount >= 2) || phraseMatch
            }
            if (!accepted) continue

            val tierBonus = when {
                recall >= 0.85 || phraseMatch -> 0.30
                else -> 0.10
            }
            val phraseBonus = if (phraseMatch) 0.25 else 0.0
            val score = (recall * 0.70) + (precision * 0.20) + phraseBonus + tierBonus
            if (score > bestTitleScore) bestTitleScore = score
        }

        val isActorFallback: Boolean
        var finalScore: Double

        if (bestTitleScore > 0.0) {
            isActorFallback = false
            finalScore = bestTitleScore
        } else if (actorMatched && candidateHasStudio) {
            // Tier 3: allow actor+studio only when Subtitle Cat title has NO extra conflicting scene words
            val remaining = candidateCoreTokens - matchedActorTokens - brandOnlyTokens
            if (remaining.isNotEmpty()) return null
            isActorFallback = true
            finalScore = 0.35
        } else {
            return null
        }

        if (actorMatched) finalScore += 0.18
        if (candidateHasStudio) finalScore += 0.15

        // Prioritize native Hindi uploads first, then English-source translations
        when {
            row.translatedFrom.equals("Hindi", ignoreCase = true) -> finalScore += 0.20
            row.translatedFrom.equals("English", ignoreCase = true) -> finalScore += 0.08
            !row.translatedFrom.isNullOrBlank() -> finalScore -= 0.08
        }

        // Deprioritize 0-language untranslated entries unless source itself is Hindi
        if (row.languages == 0 && !row.translatedFrom.equals("Hindi", ignoreCase = true)) {
            finalScore -= 0.15
        }

        // User rating adjustment
        when {
            row.ratingTitle?.contains("good", ignoreCase = true) == true -> finalScore += 0.12
            row.ratingTitle?.contains("bad", ignoreCase = true) == true -> finalScore -= 0.18
        }

        // Deprioritize tiny sub-1KB files (e.g. 422 B, 488 B) vs complete subtitles
        when {
            row.sizeBytes in 150L..999L -> finalScore -= 0.12
            row.sizeBytes >= 2048L -> finalScore += 0.03
        }

        // Tie-breaker favoring uploads with more translated languages & downloads
        finalScore += (minOf(row.languages, 40) * 0.002) + (minOf(row.downloads, 40) * 0.001)

        return SubCatMatch(row, finalScore, isActorFallback)
    }

    private fun resolveSubtitleCatUrl(basePageUrl: String, href: String): String {
        val clean = href.trim()
        return when {
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "$subtitleCatUrl$clean"
            clean.startsWith("subs/") -> "$subtitleCatUrl/$clean"
            clean.startsWith("./") -> "${basePageUrl.substringBeforeLast("/")}/${clean.removePrefix("./")}"
            clean.startsWith("../") -> {
                var parent = basePageUrl.substringBeforeLast("/")
                var rel = clean
                while (rel.startsWith("../") && parent.length > subtitleCatUrl.length) {
                    parent = parent.substringBeforeLast("/")
                    rel = rel.removePrefix("../")
                }
                "$parent/$rel"
            }
            else -> "${basePageUrl.substringBeforeLast("/")}/$clean"
        }
    }
}

