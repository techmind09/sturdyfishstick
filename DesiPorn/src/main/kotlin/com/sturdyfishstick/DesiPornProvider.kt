package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class DesiPornProvider : MainAPI() {
    override var mainUrl = "https://www.desiporn.xxx"
    override var name = "DesiPorn"
    override val hasMainPage = true
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/top-all-%d.html" to "Top All",
        "$mainUrl/new-all-%d.html" to "New All",
        "$mainUrl/long-all-%d.html" to "Long All",
        "$mainUrl/actress-page-%d.html" to "Actress",
        "$mainUrl/amateur-page-%d.html" to "Amateur",
        "$mainUrl/anal-page-%d.html" to "Anal",
        "$mainUrl/aunt-page-%d.html" to "Aunt",
        "$mainUrl/bangladeshi-page-%d.html" to "Bangladeshi",
        "$mainUrl/bbw-page-%d.html" to "BBW",
        "$mainUrl/bdsm-page-%d.html" to "BDSM",
        "$mainUrl/bengali-page-%d.html" to "Bengali",
        "$mainUrl/bhabhi-page-%d.html" to "Bhabhi",
        "$mainUrl/big-ass-page-%d.html" to "Big Ass",
        "$mainUrl/big-cock-page-%d.html" to "Big Cock",
        "$mainUrl/big-tits-page-%d.html" to "Big Tits",
        "$mainUrl/blonde-page-%d.html" to "Blonde",
        "$mainUrl/blowjob-page-%d.html" to "Blowjob",
        "$mainUrl/bondage-page-%d.html" to "Bondage",
        "$mainUrl/brunette-page-%d.html" to "Brunette",
        "$mainUrl/brutal-page-%d.html" to "Brutal",
        "$mainUrl/cheating-page-%d.html" to "Cheating",
        "$mainUrl/chubby-page-%d.html" to "Chubby",
        "$mainUrl/college-page-%d.html" to "College",
        "$mainUrl/compilation-page-%d.html" to "Compilation",
        "$mainUrl/couple-page-%d.html" to "Couple",
        "$mainUrl/creampie-page-%d.html" to "Creampie",
        "$mainUrl/cuckold-page-%d.html" to "Cuckold",
        "$mainUrl/cum-in-mouth-page-%d.html" to "Cum in Mouth",
        "$mainUrl/cumshot-page-%d.html" to "Cumshot",
        "$mainUrl/cunnilingus-page-%d.html" to "Cunnilingus",
        "$mainUrl/deepthroat-page-%d.html" to "Deepthroat",
        "$mainUrl/doggystyle-page-%d.html" to "Doggystyle",
        "$mainUrl/double-penetration-page-%d.html" to "Double Penetration",
        "$mainUrl/eighteen-page-%d.html" to "Eighteen",
        "$mainUrl/facial-page-%d.html" to "Facial",
        "$mainUrl/family-fantasy-page-%d.html" to "Family Fantasy",
        "$mainUrl/fetish-page-%d.html" to "Fetish",
        "$mainUrl/fingering-page-%d.html" to "Fingering",
        "$mainUrl/foot-fetish-page-%d.html" to "Foot Fetish",
        "$mainUrl/footjob-page-%d.html" to "Footjob",
        "$mainUrl/girlfriend-page-%d.html" to "Girlfriend",
        "$mainUrl/granny-page-%d.html" to "Granny",
        "$mainUrl/group-page-%d.html" to "Group",
        "$mainUrl/hairy-page-%d.html" to "Hairy",
        "$mainUrl/handjob-page-%d.html" to "Handjob",
        "$mainUrl/hd-page-%d.html" to "HD",
        "$mainUrl/humiliation-page-%d.html" to "Humiliation",
        "$mainUrl/indian-page-%d.html" to "Indian",
        "$mainUrl/interracial-page-%d.html" to "Interracial",
        "$mainUrl/lesbian-page-%d.html" to "Lesbian",
        "$mainUrl/lingerie-page-%d.html" to "Lingerie",
        "$mainUrl/maid-page-%d.html" to "Maid",
        "$mainUrl/mallu-page-%d.html" to "Mallu",
        "$mainUrl/massage-page-%d.html" to "Massage",
        "$mainUrl/masturbation-page-%d.html" to "Masturbation",
        "$mainUrl/mature-page-%d.html" to "Mature",
        "$mainUrl/milf-page-%d.html" to "MILF",
        "$mainUrl/mom-page-%d.html" to "Mom",
        "$mainUrl/old-and-eighteen-page-%d.html" to "Old and Eighteen",
        "$mainUrl/outdoor-page-%d.html" to "Outdoor",
        "$mainUrl/pov-page-%d.html" to "POV",
        "$mainUrl/pregnant-page-%d.html" to "Pregnant",
        "$mainUrl/punjabi-page-%d.html" to "Punjabi",
        "$mainUrl/rimming-page-%d.html" to "Rimming",
        "$mainUrl/saree-page-%d.html" to "Saree",
        "$mainUrl/secretary-page-%d.html" to "Secretary",
        "$mainUrl/seduced-page-%d.html" to "Seduced",
        "$mainUrl/shaved-page-%d.html" to "Shaved",
        "$mainUrl/shower-page-%d.html" to "Shower",
        "$mainUrl/skinny-page-%d.html" to "Skinny",
        "$mainUrl/small-tits-page-%d.html" to "Small Tits",
        "$mainUrl/solo-woman-page-%d.html" to "Solo Woman",
        "$mainUrl/stockings-page-%d.html" to "Stockings",
        "$mainUrl/story-page-%d.html" to "Story",
        "$mainUrl/striptease-page-%d.html" to "Striptease",
        "$mainUrl/swallowing-page-%d.html" to "Swallowing",
        "$mainUrl/tamil-page-%d.html" to "Tamil",
        "$mainUrl/tattoo-page-%d.html" to "Tattoo",
        "$mainUrl/teacher-page-%d.html" to "Teacher",
        "$mainUrl/telugu-page-%d.html" to "Telugu",
        "$mainUrl/threesome-page-%d.html" to "Threesome",
        "$mainUrl/toy-page-%d.html" to "Toy",
        "$mainUrl/webcam-page-%d.html" to "Webcam",
        "$mainUrl/wife-page-%d.html" to "Wife"
    )

    private fun extractImageUrl(img: Element?): String? {
        if (img == null) return null
        val candidates = listOf("data-src", "data-original", "data-lazy-src", "src")
        for (attr in candidates) {
            val v = img.attr(attr).trim()
            if (v.isNotBlank() && !v.startsWith("data:image")) {
                return fixUrl(v)
            }
        }
        return null
    }

    private fun extractItemId(url: String): String? =
        Regex("/item/(\\d+)\\.html").find(url)?.groupValues?.get(1)
            ?: Regex("/link/(\\d+)\\.php").find(url)?.groupValues?.get(1)

    private fun extractPlayerPoster(doc: Document, targetUrl: String): String? {
        // 1. Fluid player pseudo poster background URL
        val style = doc.selectFirst("div.fluid_pseudo_poster")?.attr("style").orEmpty()
        val match = Regex("url\\((?:&quot;|\"|')?([^&\"')]+)(?:&quot;|\"|')?\\)").find(style)
        val fromStyle = match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
        if (fromStyle != null) return fixUrl(fromStyle)

        // 2. Exact item ID match in cards on the page (agar same video card list mein ho)
        val itemId = extractItemId(targetUrl)
        if (itemId != null) {
            val card = doc.select("div.cmain").firstOrNull { el ->
                val href = el.selectFirst("a[href]")?.attr("href").orEmpty()
                href.contains("/item/$itemId.html") || href.contains("/link/$itemId.php")
            }
            extractImageUrl(card?.selectFirst("img"))?.let { return it }
        }

        return null
    }

    private fun Element.toSearchResult(): AnimeSearchResponse? {
        val anchor = selectFirst("a[href*='/item/'], a[href*='/link/']") ?: return null
        val rawHref = anchor.attr("href").trim()
        val targetUrl = if (rawHref.contains("url=")) {
            rawHref.substringAfter("url=").substringBefore("&")
        } else {
            rawHref
        }
        val fullUrl = fixUrl(targetUrl)
        val img = selectFirst("img")
        val poster = extractImageUrl(img)
        val title = anchor.attr("title").ifBlank { img?.attr("alt").orEmpty() }.trim()
        if (title.isBlank()) return null

        return newAnimeSearchResponse(title, fullUrl, TvType.NSFW) {
            posterUrl = poster
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = request.data.format(page)
        val doc = app.get(url, referer = mainUrl).document
        val items = doc.select("div.cmain").mapNotNull { it.toSearchResult() }
        val hasNext = doc.selectFirst("a[href*='-page-${page + 1}.html'], a[href*='-${page + 1}.html']") != null
        return newHomePageResponse(request.name, items, hasNext)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val searchUrl = "$mainUrl/?search=${query.trim().replace(" ", "+")}"
        val doc = app.get(searchUrl, referer = mainUrl).document
        return doc.select("div.cmain").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val fixedUrl = fixUrl(url)
        val doc = app.get(fixedUrl, referer = mainUrl).document

        val title = doc.selectFirst("title")?.text()
            ?.substringBefore(" - desi porn")
            ?.replace(Regex("#\\d+$"), "")
            ?.trim()
            .orEmpty()
            .ifBlank { "DesiPorn Video" }

        val poster = extractPlayerPoster(doc, fixedUrl)

        val tags = doc.select("div.videobox ~ div.swidth span.tagged a, div.cmain:first-of-type span.tagged a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val recommendations = doc.select("div.cmain").mapNotNull { it.toSearchResult() }

        return newMovieLoadResponse(title, fixedUrl, TvType.NSFW, fixedUrl) {
            posterUrl = poster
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
        val doc = app.get(data, referer = mainUrl).document
        val sources = doc.select("video#desiplay source[src], a[href*='video_'][href*='.mp4'], a:contains(Download This Video)")
            .mapNotNull { el ->
                val raw = if (el.tagName() == "source") el.attr("src") else el.attr("href")
                raw.takeIf { it.isNotBlank() }
            }
            .distinct()

        if (sources.isEmpty()) return false

        sources.forEach { src ->
            val quality = Regex("(\\d{3,4}p)").find(src)?.groupValues?.get(1)?.let(::getQualityFromName)
                ?: Qualities.Unknown.value
            callback(
                newExtractorLink(
                    source = name,
                    name = "$name ${Regex("(\\d{3,4}p)").find(src)?.groupValues?.get(1) ?: ""}".trim(),
                    url = src,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = mainUrl
                    this.quality = quality
                }
            )
        }
        return true
    }
}

