package com.sturdyfishstick.desisins

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URI

class MyDesiProvider : MainAPI() {
    override var mainUrl = "https://www.mydesi98.com"
    override var name = "MyDesi"
    override val hasMainPage = true
    override var lang = "hi"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/page/" to "Latest",
        "$mainUrl/indian/page/" to "Indian",
        "$mainUrl/nri/page/" to "NRI",
        "$mainUrl/teen/page/" to "Teen",
        "$mainUrl/fingering/page/" to "Fingering",
        "$mainUrl/blowjob/page/" to "Blowjob",
        "$mainUrl/deepthroat/page/" to "Deepthroat",
        "$mainUrl/hardcore/page/" to "Hardcore",
        "$mainUrl/threesome/page/" to "Threesome",
        "$mainUrl/cuckold/page/" to "Cuckold",
        "$mainUrl/girlfriend/page/" to "Girlfriend",
        "$mainUrl/hotel/page/" to "Hotel",
        "$mainUrl/anal/page/" to "Anal",
        "$mainUrl/bangladeshi-girls/page/" to "Bangladeshi Girls",
        "$mainUrl/bengali-girls/page/" to "Bengali Girls",
        "$mainUrl/malayali-girls/page/" to "Malayali Girls",
        "$mainUrl/marathi-girls/page/" to "Marathi Girls",
        "$mainUrl/pakistani-girls/page/" to "Pakistani Girls",
        "$mainUrl/pussy-licking/page/" to "Pussy Licking",
        "$mainUrl/sri-lankan-girls/page/" to "Sri Lankan Girls",
        "$mainUrl/tamil-girls/page/" to "Tamil Girls",
        "$mainUrl/punjabi-girls/page/" to "Punjabi Girls",
        "$mainUrl/nepali-girls/page/" to "Nepali Girls"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) {
            request.data.removeSuffix("page/")
        } else {
            "${request.data}$page/"
        }
        val document = app.get(url).document
        val items = document.select("article.post").mapNotNull { it.toSearchResponse() }
        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = items.isNotEmpty()
        )
    }

    private fun Element.toSearchResponse(): SearchResponse? {
        val titleElement = selectFirst("h2.entry-title a") ?: return null
        val title = titleElement.text().trim()
        val href = fixUrlNull(titleElement.attr("href")) ?: return null
        val posterUrl = fixUrlNull(
            selectFirst(".post-image img")?.let { img ->
                img.attr("data-src").ifEmpty { img.attr("src") }
            }
        )

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("$mainUrl/?s=$query").document
        return document.select("article.post").mapNotNull { it.toSearchResponse() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document
        val title = document.selectFirst("h1.entry-title")?.text()?.trim() ?: return null
        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst(".post-image img")?.attr("src")
        )
        val description = document.selectFirst(".entry-content p")?.text()?.trim()
        val tags = document.select(".tags-links a").map { it.text().trim() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
            this.tags = tags
        }
    }

    private fun originOf(url: String): String = try {
        val uri = URI(url)
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        "${uri.scheme}://${uri.host}$portPart"
    } catch (_: Exception) {
        mainUrl
    }

    private suspend fun emitStream(
        streamUrl: String,
        refererUrl: String,
        label: String,
        callback: (ExtractorLink) -> Unit
    ) {
        val isHls = streamUrl.contains(".m3u8", ignoreCase = true)
        callback.invoke(
            newExtractorLink(
                source = name,
                name = label,
                url = streamUrl,
                type = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = refererUrl
                this.quality = Qualities.Unknown.value
            }
        )
    }

    private suspend fun extractStreamsFromHtml(
        html: String,
        refererUrl: String,
        labelPrefix: String,
        seenUrls: MutableSet<String>,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        val mediaRegex = Regex(
            """https?://[^\s"'<>\\)]+\.(?:m3u8|mp4)(?:\?[^\s"'<>\\)]*)?""",
            RegexOption.IGNORE_CASE
        )

        mediaRegex.findAll(html).forEach { match ->
            val rawUrl = match.value.replace("\\/", "/")
            if (seenUrls.add(rawUrl)) {
                found = true
                val suffix = if (rawUrl.contains(".m3u8", ignoreCase = true)) "HLS" else "MP4"
                emitStream(rawUrl, refererUrl, "$labelPrefix $suffix", callback)
            }
        }

        Regex("""eval\(function\(p,a,c,k,e,[dr]\).*?\)\)""", RegexOption.DOT_MATCHES_ALL)
            .findAll(html)
            .forEach { packed ->
                val unpacked = getAndUnpack(packed.value)
                if (!unpacked.isNullOrBlank()) {
                    mediaRegex.findAll(unpacked).forEach { match ->
                        val rawUrl = match.value.replace("\\/", "/")
                        if (seenUrls.add(rawUrl)) {
                            found = true
                            val suffix = if (rawUrl.contains(".m3u8", ignoreCase = true)) "Packed HLS" else "Packed MP4"
                            emitStream(rawUrl, refererUrl, "$labelPrefix $suffix", callback)
                        }
                    }
                }
            }

        return found
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val userAgent =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        val headers = mapOf("Referer" to mainUrl, "User-Agent" to userAgent)
        val response = app.get(data, headers = headers)
        val document = response.document
        val seenUrls = mutableSetOf<String>()
        var found = false

        document.select("video source, video[src]").forEach { el ->
            val src = fixUrlNull(el.attr("src"))
            if (!src.isNullOrBlank() && seenUrls.add(src)) {
                found = true
                emitStream(src, data, "$name Direct", callback)
            }
        }

        val iframeUrls = document.select(".entry-content iframe, iframe[src*='tpead.net']")
            .mapNotNull { iframe ->
                fixUrlNull(iframe.attr("data-src").ifEmpty { iframe.attr("src") })
            }
            .distinct()

        for (iframeUrl in iframeUrls) {
            val embedHeaders = mapOf(
                "Referer" to data,
                "Origin" to originOf(data),
                "User-Agent" to userAgent
            )

            if (loadExtractor(iframeUrl, data, subtitleCallback, callback)) {
                found = true
            }

            try {
                val embedRes = app.get(iframeUrl, headers = embedHeaders)
                embedRes.document.select("video source, video[src]").forEach { el ->
                    val src = fixUrlNull(el.attr("src"))
                    if (!src.isNullOrBlank() && seenUrls.add(src)) {
                        found = true
                        emitStream(src, iframeUrl, "Tpead Direct", callback)
                    }
                }
                if (extractStreamsFromHtml(embedRes.text, iframeUrl, "Tpead", seenUrls, callback)) {
                    found = true
                }
            } catch (_: Exception) {
                // Ignore blocked or timed-out embeds if another source succeeds
            }
        }

        if (!found && extractStreamsFromHtml(response.text, data, name, seenUrls, callback)) {
            found = true
        }

        return found
    }
}

