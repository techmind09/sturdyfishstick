package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class APornVideoProvider : MainAPI() {
    override var mainUrl = "https://www.apornvideo.com"
    override var name = "APornVideo"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        "$mainUrl/" to "Hot Videos",
        "$mainUrl/videos/" to "Most Recent",
        "$mainUrl/videos/?sort=views" to "Most Viewed",
        "$mainUrl/videos/?sort=top" to "Best Rated",
        // Main categories & tags from HTML
        "$mainUrl/porn/indian/" to "Indian",
        "$mainUrl/porn/desi/" to "Desi",
        "$mainUrl/porn/japanese/" to "Japanese",
        "$mainUrl/porn/homemade/" to "Homemade",
        "$mainUrl/porn/amateur/" to "Amateur",
        "$mainUrl/porn/stepmom/" to "Stepmom",
        "$mainUrl/porn/family-sex/" to "Family Sex",
        "$mainUrl/porn/big-ass/" to "Big Ass",
        "$mainUrl/porn/housewife/" to "Housewife",
        "$mainUrl/porn/big-cock/" to "Big Cock",
        "$mainUrl/porn/doggy-style/" to "Doggy Style",
        "$mainUrl/porn/wife/" to "Wife",
        "$mainUrl/porn/brunette/" to "Brunette",
        "$mainUrl/porn/amateur-blowjob/" to "Amateur Blowjob",
        "$mainUrl/porn/cowgirl/" to "Cowgirl",
        "$mainUrl/porn/first-time/" to "First Time",
        "$mainUrl/porn/missionary/" to "Missionary",
        "$mainUrl/porn/pornstar/" to "Pornstar",
        "$mainUrl/porn/fucking/" to "Fucking",
        "$mainUrl/porn/bbc/" to "BBC",
        "$mainUrl/porn/anal/" to "Anal",
        "$mainUrl/porn/big-boobs/" to "Big Boobs",
        "$mainUrl/porn/sex/" to "Sex",
        "$mainUrl/porn/masturbation/" to "Masturbation",
        "$mainUrl/porn/blowjob/" to "Blowjob",
        "$mainUrl/porn/4k/" to "4K",
        "$mainUrl/porn/exclusive/" to "Exclusive",
        "$mainUrl/porn/lesbian/" to "Lesbian",
        "$mainUrl/porn/asian/" to "Asian",
        "$mainUrl/porn/teen/" to "Teen",
        "$mainUrl/porn/milf/" to "MILF",
        "$mainUrl/porn/latina/" to "Latina",
        "$mainUrl/porn/threesome/" to "Threesome",
        "$mainUrl/porn/cosplay/" to "Cosplay",
        "$mainUrl/porn/feet/" to "Feet",
        "$mainUrl/porn/gang-bang/" to "Gang Bang",
        "$mainUrl/porn/outdoor/" to "Outdoor",
        "$mainUrl/porn/bdsm/" to "BDSM",
        "$mainUrl/porn/pawg/" to "PAWG",
        "$mainUrl/porn/petite/" to "Petite",
        "$mainUrl/porn/double-penetration/" to "Double Penetration",
        "$mainUrl/porn/striptease/" to "Striptease",
        "$mainUrl/porn/deep-throat/" to "Deep Throat",
        // Extra video page tags & "Explore other categories"
        "$mainUrl/porn/blonde/" to "Blonde",
        "$mainUrl/porn/facial/" to "Facial",
        "$mainUrl/porn/hd/" to "HD",
        "$mainUrl/porn/blonde-blowjob/" to "Blonde Blowjob",
        "$mainUrl/porn/moneyshot/" to "Moneyshot",
        "$mainUrl/porn/playing-the-flute/" to "Playing The Flute",
        "$mainUrl/porn/sucking/" to "Sucking",
        "$mainUrl/porn/pounding/" to "Pounding",
        "$mainUrl/porn/blowjob-facial/" to "Blowjob Facial",
        "$mainUrl/porn/railed/" to "Railed",
        "$mainUrl/porn/german/" to "German",
        "$mainUrl/porn/european/" to "European",
        "$mainUrl/porn/blonde-bareback/" to "Blonde Bareback",
        "$mainUrl/porn/piston/" to "Piston",
        // "People also search" categories
        "$mainUrl/porn/filipina-bareback/" to "Filipina Bareback",
        "$mainUrl/porn/belt/" to "Belt",
        "$mainUrl/porn/nerdy-threesome/" to "Nerdy Threesome",
        "$mainUrl/porn/spanish-threesome/" to "Spanish Threesome",
        "$mainUrl/porn/teen-bikini/" to "Teen Bikini",
        "$mainUrl/porn/playful/" to "Playful",
        "$mainUrl/porn/ripped-shorts/" to "Ripped Shorts",
        "$mainUrl/porn/micro-shorts/" to "Micro Shorts",
        "$mainUrl/porn/eye-cum/" to "Eye Cum",
        "$mainUrl/porn/studio/" to "Studio",
        "$mainUrl/porn/italian-bareback/" to "Italian Bareback",
        "$mainUrl/porn/stiff/" to "Stiff",
        "$mainUrl/porn/hispanic-gangbang/" to "Hispanic Gangbang",
        "$mainUrl/porn/dap/" to "DAP",
        "$mainUrl/porn/mexican-bareback/" to "Mexican Bareback"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            if (request.data.contains("?")) {
                val base = request.data.substringBefore("?")
                val query = request.data.substringAfter("?")
                "${base.trimEnd('/')}/$page/?$query"
            } else {
                "${request.data.trimEnd('/')}/$page/"
            }
        }

        val document = app.get(url).document
        val homeList = mutableListOf<HomePageList>()

        if (page == 1 && request.name == "Hot Videos") {
            val recs = document.select("#recs-rail article[data-card='true']")
                .mapNotNull { it.toSearchResult() }
            if (recs.isNotEmpty()) {
                homeList.add(HomePageList("Recommended", recs, isHorizontalImages = true))
            }
        }

        val items = document.select("div.grid article[data-card='true'], article[data-card='true']")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }

        if (items.isNotEmpty()) {
            homeList.add(HomePageList(request.name, items, isHorizontalImages = true))
        }

        return newHomePageResponse(homeList, hasNext = items.isNotEmpty())
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a[data-rail-anchor='true']")
            ?: this.selectFirst("a[href*='/video/']")
            ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null

        val title = anchor.attr("aria-label").takeIf { it.isNotBlank() }
            ?: this.selectFirst("div.flex.items-start a")?.text()?.trim()
            ?: return null

        val img = this.selectFirst("picture img")
        val rawPoster = img?.attr("src")?.takeIf { it.isNotBlank() }
            ?: img?.attr("data-src")
        val posterUrl = fixUrlNull(rawPoster)

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val slug = query.trim().lowercase().replace(Regex("\\s+"), "-")
        val searchUrl = "$mainUrl/porn/${java.net.URLEncoder.encode(slug, "UTF-8")}/"

        val document = app.get(searchUrl).document
        return document.select("article[data-card='true']")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document

        val title = document.selectFirst("main h1")?.text()?.trim()
            ?: document.selectFirst("meta[property='og:title']")
                ?.attr("content")
                ?.substringBefore("|")
                ?.trim()
            ?: return null

        val description = document.selectFirst("#video-about")?.text()?.trim()
            ?: document.selectFirst("meta[property='og:description']")?.attr("content")?.trim()

        val poster = fixUrlNull(
            document.selectFirst("video")?.attr("poster")
                ?: document.selectFirst("meta[property='og:image']")?.attr("content")
        )

        val tags = document.select("nav[aria-label='Video tags'] a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }

        val recommendations = document.select("section[aria-labelledby='related-title'] article[data-card='true']")
            .mapNotNull { it.toSearchResult() }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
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
        var found = false

        val videoSources = mutableListOf<String>()
        document.selectFirst("video")?.attr("src")?.takeIf { it.isNotBlank() }?.let {
            videoSources.add(it)
        }
        document.select("video source").forEach { source ->
            source.attr("src").takeIf { it.isNotBlank() }?.let { videoSources.add(it) }
        }

        if (videoSources.isEmpty()) {
            val html = document.html()
            val regex = Regex("""https?://[^"'\\\s]+\.(?:mp4|m3u8)[^"'\\\s]*""")
            regex.findAll(html).forEach { match ->
                val link = match.value.replace("\\u0026", "&")
                if (!link.contains("preview.mp4")) {
                    videoSources.add(link)
                }
            }
        }

        videoSources.distinct().forEach { rawSrc ->
            val streamUrl = fixUrl(rawSrc)
            val isM3u8 = streamUrl.contains(".m3u8", ignoreCase = true)

            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = name,
                    url = streamUrl,
                    type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = Qualities.Unknown.value
                }
            )
            found = true
        }

        return found
    }
}
