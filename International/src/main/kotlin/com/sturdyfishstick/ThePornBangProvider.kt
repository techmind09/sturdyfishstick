package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class ThePornBangProvider : MainAPI() {
    override var mainUrl = "https://www.thepornbang.com"
    override var name = "ThePornBang"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val defaultHeaders = mapOf(
            "User-Agent" to USER_AGENT,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )
    }

    override val mainPage = mainPageOf(
        "$mainUrl/videos_45/" to "New Videos",
        "$mainUrl/top-rated_30/" to "Top Rated",
        "$mainUrl/most-viewed_26/" to "Most Viewed",
        "$mainUrl/category/4k_c30/" to "4K",
        "$mainUrl/category/big-tits_c45/" to "Big Tits",
        "$mainUrl/category/blowjob_c8/" to "Blowjob",
        "$mainUrl/category/milf_c42/" to "MILF",
        "$mainUrl/category/big-ass_c42/" to "Big Ass",
        "$mainUrl/category/blonde_c28/" to "Blonde",
        "$mainUrl/category/teen18_c4/" to "Teen 18+",
        "$mainUrl/category/threesome_c24/" to "Threesome",
        "$mainUrl/category/anal_c28/" to "Anal",
        "$mainUrl/category/lesbian_c13/" to "Lesbian",
        "$mainUrl/category/bbc_c7/" to "BBC",
        "$mainUrl/category/hardcore_c4/" to "Hardcore",
        "$mainUrl/category/asian_c11/" to "Asian",
        "$mainUrl/category/latina_c25/" to "Latina",
        "$mainUrl/tag/indian_t1/" to "Indian"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            "${request.data.trimEnd('/')}/$page/"
        }

        val doc = app.get(url, headers = defaultHeaders).document
        val items = doc.select("div.row.item a.thumb[href*=/video/]")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        val hasNext = items.isNotEmpty()
        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = hasNext
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val cleanQuery = query.trim().replace("\\s+".toRegex(), "-")
        val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
        val url = "$mainUrl/search/$encodedQuery/"

        val doc = app.get(url, headers = defaultHeaders).document
        return doc.select("div.row.item a.thumb[href*=/video/]")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }
    }

    private fun Element.toSearchResponse(): SearchResponse? {
        val href = fixUrlNull(this.attr("href")) ?: return null
        if (!href.contains("/video/")) return null

        val title = this.attr("title").trim().takeIf { it.isNotBlank() }
            ?: this.selectFirst("span.text[itemprop=name], span.text")?.text()?.trim()
            ?: return null

        val imgEl = this.selectFirst("img.thumb-img") ?: this.selectFirst("img[itemprop=thumbnail]")
        val rawPoster = imgEl?.attr("data-original")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: imgEl?.attr("data-src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: imgEl?.attr("src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val qualityBadge = this.selectFirst("span.hd-icon")?.text()?.trim()
        val quality = when {
            qualityBadge.equals("4K", ignoreCase = true) -> SearchQuality.UHD
            this.selectFirst("span.hd-icon.full") != null -> SearchQuality.HD
            qualityBadge.equals("HD", ignoreCase = true) -> SearchQuality.HD
            else -> null
        }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = quality
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url, headers = defaultHeaders).document

        val title = doc.selectFirst("h1.title-name")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null

        val poster = fixUrlNull(
            doc.selectFirst("meta[property=og:image]")?.attr("content")
                ?: doc.selectFirst("meta[name=twitter:image]")?.attr("content")
        )

        val plot = doc.selectFirst("p.text-description")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val duration = doc.selectFirst("meta[property=video:duration]")
            ?.attr("content")
            ?.toIntOrNull()
            ?.div(60)

        val year = doc.selectFirst("meta[property=ya:ovs:upload_date]")
            ?.attr("content")
            ?.substringBefore("-")
            ?.toIntOrNull()

        val tags = doc.select("div.video-info ul.list-btn li.item a.btn")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val actors = doc.select("div.video-info li.wrap-model").mapNotNull { modelEl ->
            val actorName = modelEl.selectFirst("a[itemprop=actor] span[itemprop=name], a[itemprop=actor]")
                ?.text()
                ?.trim()
                ?: return@mapNotNull null
            val actorImg = fixUrlNull(modelEl.selectFirst("div.drop-model img")?.attr("src"))
            Actor(actorName, actorImg)
        }

        val recommendations = doc.select(
            "#list_videos_related_videos_items a.thumb[href*=/video/], #list_videos_related_right_items a.thumb[href*=/video/]"
        ).mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.duration = duration
            this.year = year
            this.tags = tags
            this.recommendations = recommendations
            if (actors.isNotEmpty()) {
                addActors(actors)
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val response = app.get(data, headers = defaultHeaders)
        val html = response.text

        val cookieHeader = response.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val streamHeaders = buildMap {
            put("User-Agent", USER_AGENT)
            put("Referer", "$mainUrl/")
            if (cookieHeader.isNotBlank()) {
                put("Cookie", cookieHeader)
            }
        }

        val licenseCode = Regex("""license_code\s*:\s*['"]([^'"]+)['"]""")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)

        val labelMap = Regex("""(video_(?:alt_)?url\d*_text)\s*:\s*['"]([^'"]+)['"]""")
            .findAll(html)
            .associate { it.groupValues[1] to it.groupValues[2].trim() }

        val urlMatches = Regex("""(video_(?:alt_)?url\d*)\s*:\s*['"]([^'"]+)['"]""")
            .findAll(html)
            .toList()

        data class StreamCandidate(
            val url: String,
            val label: String,
            val qualityInt: Int
        )

        val candidates = mutableListOf<StreamCandidate>()

        for (match in urlMatches) {
            val key = match.groupValues[1]
            var rawUrl = match.groupValues[2].trim()
            if (rawUrl.isBlank()) continue

            if (rawUrl.startsWith("function/0/") && !licenseCode.isNullOrBlank()) {
                rawUrl = decodeKvsUrl(rawUrl, licenseCode)
            }

            val finalUrl = fixUrl(rawUrl)
            if (!finalUrl.startsWith("http")) continue

            val rawLabel = labelMap["${key}_text"]
                ?: Regex("""-(\d+)\.mp4""").find(finalUrl)?.groupValues?.getOrNull(1)
                ?: "HD"

            val numericQuality = Regex("""(\d+)""").find(rawLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val displayLabel = when {
                rawLabel.equals("2160", ignoreCase = true) -> "2160p 4K"
                numericQuality > 0 -> "${numericQuality}p"
                else -> rawLabel
            }

            candidates.add(
                StreamCandidate(
                    url = finalUrl,
                    label = displayLabel,
                    qualityInt = getQualityFromName(rawLabel)
                )
            )
        }

        if (candidates.isNotEmpty()) {
            candidates
                .distinctBy { it.url }
                .sortedByDescending { it.qualityInt }
                .forEach { stream ->
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name = "${this.name} ${stream.label}",
                            url = stream.url,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = "$mainUrl/"
                            this.quality = stream.qualityInt
                            this.headers = streamHeaders
                        }
                    )
                }
            return true
        }

        // Fallback via WebViewResolver if flashvars are dynamically injected
        val resolvedUrl = app.get(
            data,
            headers = defaultHeaders,
            interceptor = WebViewResolver(
                interceptUrl = Regex("""(/get_stream/|\.mp4|\.m3u8)"""),
                additionalUrls = listOf(Regex("""(/get_stream/|\.mp4|\.m3u8)""")),
                useOkhttp = false,
                timeout = 15_000L
            )
        ).url

        if (resolvedUrl.contains("/get_stream/") || resolvedUrl.contains(".mp4") || resolvedUrl.contains(".m3u8")) {
            val isHls = resolvedUrl.contains(".m3u8")
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = resolvedUrl,
                    type = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = Qualities.Unknown.value
                    this.headers = streamHeaders
                }
            )
            return true
        }

        return false
    }

    private fun decodeKvsUrl(encodedUrl: String, licenseCode: String): String {
        val clean = encodedUrl.removePrefix("function/0/")
        val parts = clean.split("/")
        if (parts.size < 6) return clean

        val hash = parts[5]
        if (hash.length < 32) return clean

        val digits = licenseCode.filter { it.isDigit() }
        if (digits.isEmpty()) return clean

        val half = digits.length / 2
        val part1 = digits.substring(0, half).toLongOrNull() ?: 0L
        val part2 = digits.substring(half).toLongOrNull() ?: 0L
        val seed = (part1 + part2).toString()

        val key = buildString {
            for (i in 0 until 32) {
                val sum = (digits[i % digits.length].digitToInt()) + (seed[i % seed.length].digitToInt())
                append(sum % 10)
            }
        }

        val chars = hash.substring(0, 32).toCharArray()
        for (i in 31 downTo 0) {
            var swapIdx = i
            for (j in i until 32) {
                swapIdx += key[j].digitToInt()
            }
            swapIdx %= 32
            val tmp = chars[i]
            chars[i] = chars[swapIdx]
            chars[swapIdx] = tmp
        }

        val newParts = parts.toMutableList()
        newParts[5] = String(chars) + hash.substring(32)
        return newParts.joinToString("/")
    }
}
