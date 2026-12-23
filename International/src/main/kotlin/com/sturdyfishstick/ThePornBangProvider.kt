package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class ThePornBangProvider : MainAPI() {
    override var mainUrl = "https://www.thepornbang.com"
    override var name = "ThePornBang"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        // Main Sections
        "$mainUrl/videos_45/" to "New Exclusive Videos",
        "$mainUrl/top-rated_30/" to "Best / Top Rated",
        "$mainUrl/most-viewed_26/" to "Hot / Most Viewed",

        // Categories (41)
        "$mainUrl/category/4k_c30/" to "4K",
        "$mainUrl/category/big-tits_c45/" to "Big Tits",
        "$mainUrl/category/blowjob_c8/" to "Blowjob",
        "$mainUrl/category/milf_c42/" to "MILF",
        "$mainUrl/category/big-ass_c42/" to "Big Ass",
        "$mainUrl/category/blonde_c28/" to "Blonde",
        "$mainUrl/category/teen18_c4/" to "Teen18+",
        "$mainUrl/category/threesome_c24/" to "Threesome",
        "$mainUrl/category/anal_c28/" to "Anal",
        "$mainUrl/category/lesbian_c13/" to "Lesbian",
        "$mainUrl/category/bbc_c8/" to "BBC",
        "$mainUrl/category/hardcore_c4/" to "Hardcore",
        "$mainUrl/category/big-dick-worship_c3/" to "Big Dick Worship",
        "$mainUrl/category/cheating-caught_c38/" to "Cheating Caught",
        "$mainUrl/category/brunette_c5/" to "Brunette",
        "$mainUrl/category/stepmom_c48/" to "Stepmom",
        "$mainUrl/category/creampie_c22/" to "Creampie",
        "$mainUrl/category/feet_c14/" to "Feet",
        "$mainUrl/category/latina_c25/" to "Latina",
        "$mainUrl/category/mom_c5/" to "Mom",
        "$mainUrl/category/small-tits_c3/" to "Small Tits",
        "$mainUrl/category/natural-tits_c7/" to "Natural Tits",
        "$mainUrl/category/handjob_c2/" to "Handjob",
        "$mainUrl/category/squirt_c19/" to "Squirt",
        "$mainUrl/category/interracial_c5/" to "Interracial",
        "$mainUrl/category/red-head_c8/" to "Red Head",
        "$mainUrl/category/sneaky_c22/" to "Sneaky",
        "$mainUrl/category/rough-sex_c9/" to "Rough Sex",
        "$mainUrl/category/sister_c2/" to "Sister",
        "$mainUrl/category/shower_c17/" to "Shower",
        "$mainUrl/category/massage_c20/" to "Massage",
        "$mainUrl/category/black_c10/" to "Black",
        "$mainUrl/category/asian_c11/" to "Asian",
        "$mainUrl/category/family-taboo_c2/" to "Family Taboo",
        "$mainUrl/category/step-sister_c11/" to "Step Sister",
        "$mainUrl/category/bdsm_c1/" to "BDSM",
        "$mainUrl/category/stepdaughter_c18/" to "Stepdaughter",
        "$mainUrl/category/gangbang_c18/" to "Gangbang",
        "$mainUrl/category/cuckold_c1/" to "Cuckold",
        "$mainUrl/category/wife_c1/" to "Wife",
        "$mainUrl/category/cheating_c2/" to "Cheating",

        // Channels / Studios (24)
        "$mainUrl/studio/evil-angel_s3/" to "Channel: Evil Angel",
        "$mainUrl/studio/nubile-films_s1/" to "Channel: Nubile Films",
        "$mainUrl/studio/sexmex_s34/" to "Channel: SexMex",
        "$mainUrl/studio/private_s1/" to "Channel: Private",
        "$mainUrl/studio/jules-jordan_s3/" to "Channel: Jules Jordan",
        "$mainUrl/studio/wifey_s17/" to "Channel: WIFEY",
        "$mainUrl/studio/onlytarts_s1/" to "Channel: OnlyTarts",
        "$mainUrl/studio/new-sensations_s3/" to "Channel: New Sensations",
        "$mainUrl/studio/porn-fidelity_s10/" to "Channel: Porn Fidelity",
        "$mainUrl/studio/filthy-kings_s12/" to "Channel: Filthy Kings",
        "$mainUrl/studio/tushy_s46/" to "Channel: Tushy",
        "$mainUrl/studio/pure-taboo_s4/" to "Channel: Pure Taboo",
        "$mainUrl/studio/blacked_s42/" to "Channel: Blacked",
        "$mainUrl/studio/hot-wife-xxx_s1/" to "Channel: Hot Wife XXX",
        "$mainUrl/studio/mom-lover_s1/" to "Channel: Mom Lover",
        "$mainUrl/studio/deeper_s1/" to "Channel: Deeper",
        "$mainUrl/studio/family-strokes_s2/" to "Channel: Family Strokes",
        "$mainUrl/studio/bratty-sis_s1/" to "Channel: Bratty Sis",
        "$mainUrl/studio/naughty-america_s4/" to "Channel: Naughty America",
        "$mainUrl/studio/perv-mom_s3/" to "Channel: Perv Mom",
        "$mainUrl/studio/adult-time_s3/" to "Channel: Adult Time",
        "$mainUrl/studio/pornworld_s10/" to "Channel: PornWorld",
        "$mainUrl/studio/vixen_s46/" to "Channel: Vixen",
        "$mainUrl/studio/porn-mega-load_s10/" to "Channel: Porn Mega Load"
    )

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a.thumb") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null

        val title = anchor.selectFirst("span.text")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: anchor.attr("title").trim()
        if (title.isBlank()) return null

        val img = anchor.selectFirst("img.thumb-img")
        val rawPoster = img?.attr("data-original")?.takeIf { it.isNotBlank() }
            ?: img?.attr("src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val hdIcon = anchor.selectFirst("span.hd-icon")
        val quality = when {
            hdIcon?.hasClass("qhd") == true || hdIcon?.text()?.contains("4K", ignoreCase = true) == true -> SearchQuality.UHD
            hdIcon != null -> SearchQuality.HD
            else -> null
        }

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = quality
        }
    }

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = if (page <= 1) {
            request.data
        } else {
            "${request.data.trimEnd('/')}/$page/"
        }

        val document = app.get(url).document
        val items = document.select("div.thumbs div.row.item")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = items,
                isHorizontalImages = true
            ),
            hasNext = items.isNotEmpty()
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val slug = query.trim().replace(Regex("\\s+"), "-")
        val encodedQuery = URLEncoder.encode(slug, "UTF-8")
        val searchUrl = "$mainUrl/search/$encodedQuery/"

        val document = app.get(searchUrl).document
        return document.select("div.thumbs div.row.item")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("h1.title-name")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: "Untitled"

        val poster = fixUrlNull(
            document.selectFirst("meta[property=og:image]")?.attr("content")
        )

        val description = document.selectFirst("p.text-description")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val durationMinutes = document.selectFirst("meta[property=video:duration]")
            ?.attr("content")
            ?.toIntOrNull()
            ?.div(60)

        val tags = document.select(
            "div.video-info a[href*='/category/'], div.video-info a[href*='/tag/'], div.video-info a[href*='/studio/']"
        ).map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val actors = document.select("div.video-info a[href*='/pornstar/']").mapNotNull { el ->
            val actorName = el.text().trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val actorImg = fixUrlNull(el.parent()?.selectFirst("img")?.attr("src"))
            ActorData(Actor(actorName, actorImg))
        }

        val recommendations = document.select(
            "#list_videos_related_videos_items div.row.item, #list_videos_related_right_items div.row.item"
        ).mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
            this.duration = durationMinutes
            this.tags = tags
            if (actors.isNotEmpty()) this.actors = actors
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
        val scriptData = document.select("script").joinToString("\n") { it.data() }

        val urlRegex = Regex("""(video(?:_alt)?_url\d*)\s*:\s*['"](https?://[^'"]+\.mp4[^'"]*)['"]""")
        val labelRegex = Regex("""(video(?:_alt)?_url\d*)_text\s*:\s*['"]([^'"]+)['"]""")

        val labelsMap = labelRegex.findAll(scriptData).associate {
            it.groupValues[1] to it.groupValues[2].trim()
        }

        val streams = urlRegex.findAll(scriptData).mapNotNull { match ->
            val key = match.groupValues[1]
            val streamUrl = match.groupValues[2].trim()
            if (streamUrl.isBlank()) return@mapNotNull null

            val qualityLabel = labelsMap[key]
                ?: Regex("""-(\d{3,4})\.mp4""").find(streamUrl)?.groupValues?.getOrNull(1)
                ?: "480"

            val qualityValue = qualityLabel.filter { it.isDigit() }.toIntOrNull() ?: 480
            Triple(qualityValue, qualityLabel, streamUrl)
        }.distinctBy { it.third }
            .sortedByDescending { it.first }
            .toList()

        if (streams.isNotEmpty()) {
            streams.forEach { (_, qualityLabel, streamUrl) ->
                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = "${this.name} ${qualityLabel}p",
                        url = streamUrl,
                        type = ExtractorLinkType.VIDEO
                    ) {
                        this.referer = data
                        this.quality = getQualityFromName(qualityLabel)
                    }
                )
            }
            return true
        }

        val fallbackSrc = fixUrlNull(
            document.selectFirst("video source[src], video[src]")?.attr("src")
        )
        if (!fallbackSrc.isNullOrBlank()) {
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = fallbackSrc,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = data
                    this.quality = Qualities.Unknown.value
                }
            )
            return true
        }

        return false
    }
}

