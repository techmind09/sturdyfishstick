package com.sturdyfishstick.brazzpw

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class FullVideosProvider : MainAPI() {
    override var mainUrl = "https://www.fullporn.to"
    override var name = "FullPorn"
    override val hasMainPage = true
    override var lang = "en"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    // Main Page: Feeds, Top Studios/Networks, Categories & Trending Genres/Tags
    override val mainPage = mainPageOf(
        // Main Feeds
        "$mainUrl/latest-updates/" to "Latest Videos",
        "$mainUrl/most-popular/week/" to "Trending This Week",
        "$mainUrl/top-rated/" to "Top Rated",
        "$mainUrl/most-popular/" to "Most Viewed",

        // Studios & Networks (from Full.html header/JSON-LD & video cards)
        "$mainUrl/networks/blacked/" to "Studio: BLACKED",
        "$mainUrl/networks/sexmex/" to "Studio: SEXMEX",
        "$mainUrl/networks/teamskeet-com/" to "Studio: Team Skeet",
        "$mainUrl/networks/freeze/" to "Studio: Freeze",
        "$mainUrl/networks/nubiles-porn-com/" to "Studio: Nubiles Porn",
        "$mainUrl/networks/adult-time/" to "Studio: Adult Time",
        "$mainUrl/networks/tushy-com/" to "Studio: TUSHY",
        "$mainUrl/networks/private/" to "Studio: Private",
        "$mainUrl/networks/woodman-casting/" to "Studio: Woodman Casting",
        "$mainUrl/networks/naughtyamerica-com/" to "Studio: Naughty America",
        "$mainUrl/networks/mom-lover/" to "Studio: Mom Lover",
        "$mainUrl/networks/hotguysfuck/" to "Studio: HotGuysFuck",
        "$mainUrl/networks/kink-com/" to "Studio: Kink",
        "$mainUrl/networks/rocco-siffredi/" to "Studio: Rocco Siffredi",
        "$mainUrl/sites/milfy/" to "Channel: MILFY",
        "$mainUrl/sites/my-pervy-family/" to "Channel: My Pervy Family",
        "$mainUrl/sites/bad-milfs/" to "Channel: Bad Milfs",
        "$mainUrl/sites/lustery/" to "Channel: Lustery",
        "$mainUrl/sites/nubile-films/" to "Channel: Nubile Films",

        // Categories & Genres (from Trending Searches & Video Categories)
        "$mainUrl/search/4k/" to "Genre: 4K Ultra HD",
        "$mainUrl/search/indian/" to "Genre: Indian",
        "$mainUrl/categories/big-tits/" to "Category: Big Tits",
        "$mainUrl/categories/blowjob/" to "Category: Blowjob",
        "$mainUrl/categories/facial/" to "Category: Facial",
        "$mainUrl/categories/handjob/" to "Category: Handjob",
        "$mainUrl/categories/blonde/" to "Category: Blonde",
        "$mainUrl/categories/doggystyle/" to "Category: Doggystyle",
        "$mainUrl/categories/missionary/" to "Category: Missionary",
        "$mainUrl/categories/big-ass/" to "Category: Big Ass",
        "$mainUrl/categories/riding/" to "Category: Riding",
        "$mainUrl/categories/interracial/" to "Category: Interracial",
        "$mainUrl/categories/pussy-licking/" to "Category: Pussy Licking",
        "$mainUrl/categories/titty-fuck/" to "Category: Titty Fuck",
        "$mainUrl/categories/bush/" to "Category: Bush",
        "$mainUrl/categories/deepthroat/" to "Category: Deepthroat",
        "$mainUrl/categories/reverse-cowgirl/" to "Category: Reverse Cowgirl",
        "$mainUrl/categories/cum-on-tits/" to "Category: Cum on Tits",
        "$mainUrl/categories/69/" to "Category: 69",
        "$mainUrl/categories/spooning/" to "Category: Spooning",
        "$mainUrl/categories/face-sitting/" to "Category: Face Sitting",
        "$mainUrl/categories/bbc-big-black-cock/" to "Category: BBC",
        "$mainUrl/search/Stepmom/" to "Genre: Stepmom",
        "$mainUrl/search/Mom/" to "Genre: Mom",
        "$mainUrl/search/Stepsister/" to "Genre: Stepsister",
        "$mainUrl/search/Dad/" to "Genre: Dad",
        "$mainUrl/search/Japanese/" to "Genre: Japanese",
        "$mainUrl/search/Anal/" to "Genre: Anal",
        "$mainUrl/search/family/" to "Genre: Family",
        "$mainUrl/search/Milf/" to "Genre: MILF",
        "$mainUrl/search/best-friend/" to "Genre: Best Friend",
        "$mainUrl/search/squirting-curvy-girls/" to "Genre: Squirting Curvy Girls",
        "$mainUrl/search/Teen/" to "Genre: Teen",
        "$mainUrl/search/Swap/" to "Genre: Swap",
        "$mainUrl/search/Housewives/" to "Genre: Housewives",
        "$mainUrl/search/asian/" to "Genre: Asian",
        "$mainUrl/search/Hijab/" to "Genre: Hijab",
        "$mainUrl/search/brazzers/" to "Genre: Brazzers",
        "$mainUrl/search/teen-love/" to "Genre: Teen Love",
        "$mainUrl/search/Oil-massage/" to "Genre: Oil Massage",
        "$mainUrl/search/Group-Sex/" to "Genre: Group Sex",
        "$mainUrl/search/Mature/" to "Genre: Mature",
        "$mainUrl/search/trans/" to "Genre: Trans",
        "$mainUrl/search/Vintage/" to "Genre: Vintage",
        "$mainUrl/search/China/" to "Genre: China",
        "$mainUrl/search/New/" to "Genre: New",
        "$mainUrl/search/lesbian/" to "Genre: Lesbian",
        "$mainUrl/search/japan/" to "Genre: Japan",
        "$mainUrl/search/Party/" to "Genre: Party",
        "$mainUrl/search/vixen/" to "Genre: Vixen",
        "$mainUrl/search/Teens/" to "Genre: Teens",
        "$mainUrl/search/Lena-Paul/" to "Genre: Lena Paul",
        "$mainUrl/search/Japanese-massage/" to "Genre: Japanese Massage",
        "$mainUrl/search/blacked/" to "Genre: Blacked",
        "$mainUrl/search/sneaky/" to "Genre: Sneaky",
        "$mainUrl/search/Black/" to "Genre: Black",
        "$mainUrl/search/bra/" to "Genre: Bra",
        "$mainUrl/search/abella-danger/" to "Genre: Abella Danger",
        "$mainUrl/search/oldje/" to "Genre: Oldje",
        "$mainUrl/search/Japanese-oil-massage/" to "Genre: Japanese Oil Massage",
        "$mainUrl/search/ass/" to "Genre: Ass",
        "$mainUrl/search/Hairy-Milf/" to "Genre: Hairy MILF",
        "$mainUrl/search/Bangbros/" to "Genre: Bangbros",
        "$mainUrl/search/sex/" to "Genre: Sex",
        "$mainUrl/search/Hairy-babes/" to "Genre: Hairy Babes",
        "$mainUrl/search/ass-fingering/" to "Genre: Ass Fingering",
        "$mainUrl/search/nubiles/" to "Genre: Nubiles",
        "$mainUrl/search/nina/" to "Genre: Nina",
        "$mainUrl/search/Hairy/" to "Genre: Hairy",
        "$mainUrl/search/Hairy-blonde/" to "Genre: Hairy Blonde"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) request.data else "${request.data}$page/"
        val document = app.get(url).document
        val home = document.select("div.list-videos div.item").mapNotNull {
            it.toSearchResult()
        }
        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = home,
                isHorizontalImages = true
            ),
            hasNext = home.isNotEmpty()
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a[href*=/videos/]") ?: return null
        val href = fixUrl(anchor.attr("href"))
        val title = this.selectFirst("strong.title")?.text()?.trim()
            ?: anchor.attr("title").trim()
        val img = this.selectFirst("img.thumb")
        val posterUrl = fixUrlNull(
            img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")?.takeIf { !it.startsWith("data:") }
        )
        val is4K = this.selectFirst("div.k4") != null

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            if (is4K) {
                this.quality = SearchQuality.UHD
            }
        }
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        val encodedQuery = query.trim().replace(" ", "-")
        val url = if (page <= 1) {
            "$mainUrl/search/$encodedQuery/"
        } else {
            "$mainUrl/search/$encodedQuery/$page/"
        }
        val document = app.get(url).document
        val results = document.select("div.list-videos div.item").mapNotNull {
            it.toSearchResult()
        }
        return results.toNewSearchResponseList()
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document

        val title = document.selectFirst("#tab_video_info .headline h1")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" - FullPorn")?.trim()
            ?: return null

        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
                ?: document.selectFirst("video[id^=video-]")?.attr("poster")
        )

        val description = document.selectFirst("meta[name=description]")?.attr("content")?.trim()

        val tags = document.select("#tab_video_info a.btn_tag").map { it.text().trim() }
        val actors = document.select("#tab_video_info a.btn_model").map { it.text().trim() }
        val channel = document.selectFirst("#tab_video_info a.btn_sponsor")?.text()?.trim()
        val network = document.selectFirst("#tab_video_info a.btn_sponsor_group")?.text()?.trim()

        val recommendations = document.select("#list_videos_related_videos_items div.item").mapNotNull {
            it.toSearchResult()
        }

        val fullPlot = buildString {
            if (!network.isNullOrBlank()) append("Network: $network\n")
            if (!channel.isNullOrBlank()) append("Studio: $channel\n")
            if (actors.isNotEmpty()) append("Cast: ${actors.joinToString(", ")}\n")
            if (!description.isNullOrBlank()) append("\n$description")
        }.trim()

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = fullPlot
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
        var foundLinks = false

        val sources = document.select("video[id^=video-] source")
        for (source in sources) {
            val videoUrl = source.attr("src").trim()
            val label = source.attr("label").trim()

            if (videoUrl.isBlank() || label.startsWith("auto", ignoreCase = true)) continue

            val qualityInt = when {
                label.contains("2160") -> Qualities.P2160.value
                label.contains("1080") -> Qualities.P1080.value
                label.contains("720") -> Qualities.P720.value
                label.contains("480") -> Qualities.P480.value
                label.contains("360") -> Qualities.P360.value
                else -> getQualityFromName(label)
            }

            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = "${this.name} ($label)",
                    url = videoUrl,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = data
                    this.quality = qualityInt
                }
            )
            foundLinks = true
        }

        if (!foundLinks) {
            val downloadUrl = document.selectFirst("a.info-buttons__download")?.attr("href")
                ?.substringBefore("?download=true")
            if (!downloadUrl.isNullOrBlank()) {
                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = "${this.name} (720p)",
                        url = downloadUrl,
                        type = ExtractorLinkType.VIDEO
                    ) {
                        this.referer = data
                        this.quality = Qualities.P720.value
                    }
                )
                foundLinks = true
            }
        }

        return foundLinks
    }
}
