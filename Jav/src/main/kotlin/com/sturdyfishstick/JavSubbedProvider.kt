package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.net.URLEncoder

private data class SubCatMatch(
    val title: String,
    val url: String,
    val score: Int
)

class JavSubbedProvider : MainAPI() {
    override var mainUrl = "https://javsubbed.net"
    override var name = "JavSubbed"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    private val subCatUrl = "https://www.subtitlecat.com"

    private val imageHeaders by lazy {
        mapOf(
            "Referer" to "$mainUrl/",
            "User-Agent" to USER_AGENT
        )
    }

    private val subCatHeaders by lazy {
        mapOf(
            "Referer" to "$subCatUrl/",
            "User-Agent" to USER_AGENT
        )
    }

    private val ignoredHyphenPrefixes = setOf(
        "PART", "EP", "DISC", "PAGE", "POST", "SEASON", "YEAR", "VER"
    )

    private val ignoredLoosePrefixes = setOf(
        "PART", "EP", "VOL", "ENG", "SUB", "SUBBED", "DISC", "PAGE", "POST",
        "SEASON", "YEAR", "MIN", "MAX", "TOP", "NEW", "HOT", "HD", "FHD",
        "UHD", "WEB", "RIP", "BLURAY", "FOR", "THE", "AND", "WITH", "FROM",
        "INTO", "OVER", "THAT", "THIS", "YOUR", "OUR", "HIS", "HER", "WHO",
        "NOW", "DAY", "ROOM", "AGE", "END", "VER", "VERSION", "HTTP", "HTTPS",
        "HTML", "PHP", "COM", "NET", "ORG", "SIZE", "CODE", "ITEM", "USER",
        "FILE", "DATA", "INFO", "LINK", "BLOG", "AV", "MP"
    )

    override val mainPage = mainPageOf(
        "$mainUrl/?filter=latest" to "New Videos",
        "$mainUrl/?filter=most-viewed" to "Most Viewed",
        "$mainUrl/?filter=popular" to "Popular Videos",
        "$mainUrl/category/english-subbed/" to "English Subbed",
        "$mainUrl/category/censored/" to "Censored",
        "$mainUrl/category/uncensored/" to "Uncensored",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else if (request.data.contains("?filter=")) {
            val parts = request.data.split("?")
            "${parts[0].trimEnd('/')}/page/$page/?${parts[1]}"
        } else {
            "${request.data.trimEnd('/')}/page/$page/"
        }

        val document = app.get(url).document
        val items = document.select("article.loop-video").mapNotNull { it.toSearchResult() }
        val hasNext = document.selectFirst("div.pagination a.next, .pagination ul li a:contains(Next)") != null || items.isNotEmpty()

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = hasNext
        )
    }

    private fun Element?.getImageAttr(): String? {
        if (this == null) return null
        val raw = attr("data-src")
            .ifBlank { attr("data-lazy-src") }
            .ifBlank { attr("data-original") }
            .ifBlank { attr("src") }
            .trim()
        return fixUrlNull(raw.takeIf { it.isNotBlank() && !it.startsWith("data:") })
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val linkTag = this.selectFirst("a") ?: return null
        val href = fixUrlNull(linkTag.attr("href")) ?: return null
        val title = this.selectFirst("header.entry-header span")?.text()?.trim()
            ?: linkTag.attr("title").trim()
        if (title.isBlank()) return null

        val posterUrl = this.selectFirst("img").getImageAttr()

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = imageHeaders
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$mainUrl/?s=$encoded"
        val document = app.get(url).document
        return document.select("article.loop-video").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("h1.entry-title")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: "Untitled"

        val poster = document.selectFirst(
            "img.wp-post-image, .inner-thumbnail img, .post-thumbnail img, .responsive-player img"
        ).getImageAttr() ?: fixUrlNull(
            document.selectFirst("meta[property=og:image], meta[name=twitter:image]")
                ?.attr("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        )

        val description = document.selectFirst(".video-description .desc-more, .video-description, meta[name=description]")
            ?.let { it.attr("content").ifBlank { it.text() } }
            ?.trim()

        val tags = document.select(".tags-list a, a[rel=tag]").map { it.text().trim() }.filter { it.isNotBlank() }

        val recommendations = document.select(".under-video-block article.loop-video, .related-videos article.loop-video")
            .mapNotNull { it.toSearchResult() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.posterHeaders = imageHeaders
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
        val document = app.get(data).document
        val pageTitle = document.selectFirst("h1.entry-title")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: ""

        val javCode = extractJavCode(pageTitle) ?: extractJavCode(data)
        val embedUrls = linkedSetOf<String>()

        document.select(".responsive-player iframe, .myiframe iframe, iframe.responsive-iframe")
            .filterNot { it.closest(".outstream-ad-overlay") != null }
            .forEach { iframe ->
                val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
                if (src.isNotBlank()) embedUrls.add(fixUrl(src))
            }

        document.select("#sourcetabs a").forEach { tab ->
            val href = tab.attr("data-src").ifBlank { tab.attr("href") }
            if (href.isNotBlank() && !href.startsWith("#")) {
                val fixed = fixUrl(href)
                if (fixed.startsWith(mainUrl) && fixed != data) {
                    runCatching {
                        val tabDoc = app.get(fixed).document
                        tabDoc.select(".responsive-player iframe, .myiframe iframe, iframe.responsive-iframe")
                            .filterNot { it.closest(".outstream-ad-overlay") != null }
                            .forEach { iframe ->
                                val src = iframe.attr("data-src").ifBlank { iframe.attr("src") }
                                if (src.isNotBlank()) embedUrls.add(fixUrl(src))
                            }
                    }
                } else {
                    embedUrls.add(fixed)
                }
            }
        }

        // Sirf Hindi subtitles allow karo (SubtitleCat + sabhi video hosts dono se)
        val emittedSubUrls = mutableSetOf<String>()
        val hindiOnlySubtitleCallback: (SubtitleFile) -> Unit = { sub ->
            if (isHindiSubtitleFile(sub)) {
                val key = sub.url.trim()
                val isNew = synchronized(emittedSubUrls) {
                    key.isNotBlank() && emittedSubUrls.add(key)
                }
                if (isNew) {
                    subtitleCallback.invoke(sub)
                }
            }
        }

        return coroutineScope {
            val subJob = if (!javCode.isNullOrBlank()) {
                launch {
                    runCatching {
                        loadSubtitleCatHindiOnly(javCode, hindiOnlySubtitleCallback)
                    }
                }
            } else null

            var found = false
            embedUrls.forEach { embedUrl ->
                val ok = runCatching {
                    loadExtractor(embedUrl, data, hindiOnlySubtitleCallback, callback)
                }.getOrDefault(false)
                if (ok) found = true
            }

            subJob?.join()
            found
        }
    }

    private fun isHindiSubtitleFile(sub: SubtitleFile): Boolean {
        val langText = sub.lang.trim()
        val lower = langText.lowercase()

        if (langText.contains("हिंदी") || langText.contains("हिन्दी")) {
            return true
        }

        if (Regex("""(?i)\b(hindi|hin|hi[-_]in)\b""").containsMatchIn(langText)) {
            return true
        }

        if (
            Regex("""(?i)^[\[\(]?hi[\]\)]?(\s*#?\d+|\s*[\(\[].*|\s+[-–—]\s+.*|\s*[-_](in|ind|cc|sdh|forced|auto|\d+))?$""")
                .matches(langText)
        ) {
            return true
        }

        // Agar host generic label ("Unknown", "Subtitle 1", blank) bheje to sirf file extension se check karo
        val isGenericLang = lower.isBlank() ||
            Regex("""(?i)^(sub(title)?s?|track|unknown|default|auto|cc|original|orig)(\s*#?\d+)?$""")
                .matches(lower)
        if (isGenericLang) {
            val decodedFile = runCatching {
                URLDecoder.decode(sub.url.substringBefore("?").replace("+", "%2B"), "UTF-8")
            }.getOrDefault(sub.url.substringBefore("?")).substringAfterLast("/")
            return Regex("""(?i)[-_.](hi|hin|hindi)\.(srt|vtt|ass|ssa)$""").containsMatchIn(decodedFile)
        }

        return false
    }

    private fun extractJavCode(input: String): String? {
        if (input.isBlank()) return null

        // 1. FC2-PPV-5028739
        Regex("""(?i)(?<![a-z0-9])FC2[-_\s]*(?:PPV[-_\s]*)?(\d{5,8})(?![0-9])""")
            .find(input)?.let { return "FC2-PPV-${it.groupValues[1]}" }

        // 2. 300MIUM-912 / 200GANA-2890
        Regex("""(?i)(?<![a-z0-9])(\d{3}[a-z]{2,5})[-_\s]+(\d{3,4})(?![0-9a-z])""")
            .find(input)?.let { return "${it.groupValues[1].uppercase()}-${it.groupValues[2]}" }

        // 3. Uncensored date code (e.g. 022823-001)
        Regex("""(?<!\d)(\d{6})[-_](\d{2,3})(?!\d)""")
            .find(input)?.let { return "${it.groupValues[1]}-${it.groupValues[2]}" }

        // 4. Standard hyphenated codes (ROE-607, DLDSS-587, C-3003, T28-612, S2MBD-012)
        Regex("""(?i)(?<![a-z0-9])([a-z]{2,6}|[a-z]\d[a-z]{1,4}|[a-z]\d{1,2}|[a-z])[-_]+(\d{3,5})(?![0-9a-z])""")
            .findAll(input)
            .forEach { m ->
                val prefix = m.groupValues[1].uppercase()
                if (prefix !in ignoredHyphenPrefixes) {
                    return "$prefix-${m.groupValues[2]}"
                }
            }

        // 5. Space-separated fallback (e.g. "Roe 607")
        Regex("""(?i)(?<![a-z0-9])([a-z]{2,6})\s+(\d{3,5})(?![0-9a-z])""")
            .findAll(input)
            .forEach { m ->
                val prefix = m.groupValues[1].uppercase()
                if (prefix !in ignoredLoosePrefixes) {
                    return "$prefix-${m.groupValues[2]}"
                }
            }

        // 6. Compact fallback without separator (e.g. "ROE607", "VENU392")
        Regex("""(?i)(?<![a-z0-9])([a-z]{2,6})(\d{3,5})(?![0-9a-z])""")
            .findAll(input)
            .forEach { m ->
                val prefix = m.groupValues[1].uppercase()
                if (prefix !in ignoredLoosePrefixes) {
                    return "$prefix-${m.groupValues[2]}"
                }
            }

        return null
    }

    private fun buildCodeMatchRegex(code: String): Regex {
        val fc2Digits = Regex("""^FC2-PPV-(\d+)$""", RegexOption.IGNORE_CASE)
            .find(code)?.groupValues?.get(1)
        if (fc2Digits != null) {
            val trimmed = fc2Digits.trimStart('0').ifEmpty { "0" }
            return Regex("""(?i)(?<![a-z0-9])FC2[-_\s.]*(?:PPV[-_\s.]*)?0*$trimmed(?![0-9])""")
        }

        val dateParts = Regex("""^(\d{6})-(\d{2,3})$""").find(code)
        if (dateParts != null) {
            return Regex("""(?<!\d)${dateParts.groupValues[1]}[-_\s.]+${dateParts.groupValues[2]}(?!\d)""")
        }

        val prefix = code.substringBeforeLast("-")
        val digits = code.substringAfterLast("-").trimStart('0').ifEmpty { "0" }
        return Regex("""(?i)(?<![a-z0-9])${Regex.escape(prefix)}[-_\s.]*0*$digits(?![0-9])""")
    }

    private fun parseMetricCount(row: Element, label: String): Int {
        return row.select("td.sub-table__metric")
            .firstOrNull { it.text().contains(label, ignoreCase = true) }
            ?.selectFirst(".sub-table__metric-value")
            ?.ownText()
            ?.trim()
            ?.filter { it.isDigit() }
            ?.toIntOrNull() ?: 0
    }

    private suspend fun loadSubtitleCatHindiOnly(
        javCode: String,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val matchRegex = buildCodeMatchRegex(javCode)
        val searchQueries = buildList {
            add(javCode)
            val compact = javCode.replace("-", "")
            if (compact != javCode) add(compact)
            val fc2Num = Regex("""^FC2-PPV-(\d+)$""").find(javCode)?.groupValues?.get(1)
            if (fc2Num != null) add(fc2Num)
        }

        val visitedPages = mutableSetOf<String>()
        val seenSrtUrls = linkedSetOf<String>()
        val hindiTracks = mutableListOf<String>()
        var checkedPages = 0
        val maxPagesToCheck = 8
        val maxHindiTracks = 4

        for (query in searchQueries) {
            if (checkedPages >= maxPagesToCheck || hindiTracks.size >= maxHindiTracks) break

            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "$subCatUrl/index.php?search=$encoded"
            val html = runCatching {
                app.get(searchUrl, headers = subCatHeaders).text
            }.getOrNull() ?: continue
            val doc = Jsoup.parse(html, searchUrl)

            val candidates = doc.select("table.sub-table tbody tr").mapNotNull { row ->
                val link = row.selectFirst("td a[href*='subs/']") ?: return@mapNotNull null
                val rawHref = link.attr("href").trim()
                val title = link.text().trim()

                if (
                    rawHref.isBlank() ||
                    title.isBlank() ||
                    title.contains("<") ||
                    rawHref.contains("<") ||
                    rawHref.contains("%3c", ignoreCase = true) ||
                    rawHref.contains("onload", ignoreCase = true)
                ) {
                    return@mapNotNull null
                }

                if (!matchRegex.containsMatchIn(title)) return@mapNotNull null

                val absUrl = link.absUrl("href").takeIf { it.startsWith("http") }
                    ?: "$subCatUrl/${rawHref.trimStart('.', '/')}"
                if (absUrl in visitedPages) return@mapNotNull null

                val rowText = row.text()
                val isGood = row.selectFirst("td.sub-table__stars")?.text()?.contains("👍") == true
                val downloads = parseMetricCount(row, "Download")
                val languages = parseMetricCount(row, "Language")

                var score = languages.coerceAtMost(100) * 15 + downloads.coerceAtMost(500)
                if (isGood) score += 300
                if (rowText.contains("translated from Hindi", ignoreCase = true)) score += 400
                if (rowText.contains("translated from Japanese", ignoreCase = true)) score += 80
                if (title.equals(javCode, ignoreCase = true)) score += 40

                SubCatMatch(title = title, url = absUrl, score = score)
            }
                .distinctBy { it.url }
                .sortedByDescending { it.score }

            for (match in candidates) {
                if (checkedPages >= maxPagesToCheck || hindiTracks.size >= maxHindiTracks) break
                if (!visitedPages.add(match.url)) continue
                checkedPages++

                val detailHtml = runCatching {
                    app.get(match.url, headers = subCatHeaders).text
                }.getOrNull() ?: continue
                val detailDoc = Jsoup.parse(detailHtml, match.url)

                detailDoc.select("a[href*='.srt']").forEach { link ->
                    if (hindiTracks.size >= maxHindiTracks) return@forEach
                    val srtUrl = link.absUrl("href").trim()
                    if (srtUrl.isBlank() || !srtUrl.startsWith("http")) return@forEach
                    if (!isHindiSubtitle(link, srtUrl)) return@forEach
                    if (seenSrtUrls.add(srtUrl)) {
                        hindiTracks.add(srtUrl)
                    }
                }
            }
        }

        hindiTracks.forEachIndexed { index, srtUrl ->
            val label = if (index == 0) {
                "Hindi - SubtitleCat ($javCode)"
            } else {
                "Hindi - SubtitleCat ($javCode) #${index + 1}"
            }
            subtitleCallback.invoke(newSubtitleFile(label, srtUrl))
        }
    }

    private fun isHindiSubtitle(link: Element, srtUrl: String): Boolean {
        val idAttr = link.attr("id").trim()
        if (idAttr.startsWith("download_", ignoreCase = true)) {
            val code = idAttr.substringAfter("_").trim().lowercase()
            return code == "hi" || code == "hin" || code == "hindi" || code == "hi-in"
        }

        val langAttr = link.attr("data-lang")
            .ifBlank { link.attr("hreflang") }
            .trim()
            .lowercase()
        if (langAttr.isNotBlank()) {
            return langAttr == "hi" || langAttr == "hin" || langAttr == "hindi" || langAttr == "hi-in"
        }

        val decodedName = runCatching {
            URLDecoder.decode(srtUrl.substringBefore("?").replace("+", "%2B"), "UTF-8")
        }.getOrDefault(srtUrl.substringBefore("?")).substringAfterLast("/")

        if (Regex("""(?i)[-_.](hi|hin|hindi)\.srt$""").containsMatchIn(decodedName)) {
            return true
        }

        if (Regex("""(?i)-([a-z]{2,3}(?:-[A-Za-z0-9]{2,4})?|orig)\.srt$""").containsMatchIn(decodedName)) {
            return false
        }

        return Regex("""(?i)\bhindi\b""").containsMatchIn(link.text())
    }
}

