package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class PornHD3xProvider : MainAPI() {
    override var mainUrl = "https://www.pornhd3x.tv"
    override var name = "PornHD3x"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    private val defaultHeaders = mapOf(
        "Referer" to "$mainUrl/"
    )

    override val mainPage = mainPageOf(
        // Main
        "premium-porn-hd" to "Latest Videos",
        "porn-hd-free-full-1080-720" to "Movies (1080p/720p)",

        // Studios / Networks (17)
        "studio/brazzers" to "Studio: Brazzers",
        "studio/realitykings" to "Studio: RealityKings",
        "studio/naughtyamerica" to "Studio: NaughtyAmerica",
        "studio/bang-bros" to "Studio: Bang Bros",
        "studio/blacked" to "Studio: Blacked",
        "studio/mofos" to "Studio: Mofos",
        "studio/vixen" to "Studio: Vixen",
        "studio/teamskeet" to "Studio: TeamSkeet",
        "studio/mylf" to "Studio: Mylf",
        "studio/fakehub" to "Studio: FakeHub",
        "studio/nubilefilms" to "Studio: NubileFilms",
        "studio/nubiles-porn" to "Studio: Nubiles-Porn",
        "studio/digitalplayground" to "Studio: DigitalPlayground",
        "studio/babes" to "Studio: Babes",
        "studio/netvideogirls" to "Studio: NetVideoGirls",
        "studio/perversefamily" to "Studio: PerverseFamily",
        "studio/horrorporn" to "Studio: HorrorPorn",

        // Categories (149)
        "category/don-t-break-me" to "Don't Break Me",
        "category/pervs-on-patrol" to "Pervs On Patrol",
        "category/dirty-masseur" to "Dirty Masseur",
        "category/brazzers-en-espanol" to "Brazzers en Español",
        "category/i-know-that-girl" to "I Know That Girl",
        "category/rk-prime" to "RK Prime",
        "category/first-time-auditions" to "First Time Auditions",
        "category/big-naturals" to "Big Naturals",
        "category/stranded-teens" to "Stranded Teens",
        "category/mike-s-apartment" to "Mike's Apartment",
        "category/happy-tugs" to "Happy Tugs",
        "category/hot-and-mean" to "Hot And Mean",
        "category/girls-gone-pink" to "Girls Gone Pink",
        "category/moms-lick-teens" to "Moms Lick Teens",
        "category/teens-like-it-big" to "Teens Like It Big",
        "category/share-my-bf" to "Share My BF",
        "category/zz-series" to "ZZ Series",
        "category/moms-bang-teens" to "Moms Bang Teens",
        "category/milf-hunter" to "Milf Hunter",
        "category/mommy-got-boobs" to "Mommy Got Boobs",
        "category/street-blowjobs" to "Street BlowJobs",
        "category/big-wet-butts" to "Big Wet Butts",
        "category/latina-sex-tapes" to "Latina Sex Tapes",
        "category/sneaky-sex" to "Sneaky Sex",
        "category/teens-love-huge-cocks" to "Teens Love Huge Cocks",
        "category/round-and-brown" to "Round and Brown",
        "category/brazzers-exxtra" to "Brazzers Exxtra",
        "category/public-pickups" to "Public Pickups",
        "category/doctor-adventures" to "Doctor Adventures",
        "category/8th-street-latinas" to "8th Street Latinas",
        "category/euro-sex-parties" to "Euro Sex Parties",
        "category/lets-try-anal" to "Lets Try Anal",
        "category/real-wife-stories" to "Real Wife Stories",
        "category/we-live-together" to "We Live Together",
        "category/big-tits-at-school" to "Big Tits at School",
        "category/monster-curves" to "Monster Curves",
        "category/pure-18" to "Pure 18",
        "category/ebony-sex-tapes" to "Ebony Sex Tapes",
        "category/baby-got-boobs" to "Baby Got Boobs",
        "category/big-butts-like-it-big" to "Big Butts Like It Big",
        "category/pornstars-like-it-big" to "Pornstars Like it Big",
        "category/milfs-like-it-big" to "Milfs Like it Big",
        "category/day-with-a-pornstar" to "Day With A Pornstar",
        "category/moms-in-control" to "Moms in control",
        "category/big-tits-at-work" to "Big Tits at Work",
        "category/cum-fiesta" to "Cum Fiesta",
        "category/mofos-b-sides" to "Mofos B Sides",
        "category/big-tits-boss" to "Big Tits Boss",
        "category/brazzers-live" to "Brazzers Live",
        "category/big-tits-in-sports" to "Big Tits In Sports",
        "category/wife" to "Wife",
        "category/bad-girl" to "Bad Girl",
        "category/sister-s-friend" to "Sister's Friend",
        "category/friend-s-girlfriend" to "Friend's Girlfriend",
        "category/girlfriend" to "Girlfriend",
        "category/boss-s-wife" to "Boss's Wife",
        "category/boss" to "Boss",
        "category/cougar" to "Cougar",
        "category/friend-s-mom" to "Friend's Mom",
        "category/porn-star" to "Porn Star",
        "category/professor" to "Professor",
        "category/girlfriend-s-friend" to "Girlfriend's Friend",
        "category/mofos-lab" to "MOFOS Lab",
        "category/reckless-in-miami" to "Reckless in Miami",
        "category/crazy-asian-gfs" to "Crazy Asian GFs",
        "category/crazy-college-gfs" to "Crazy College GFs",
        "category/gf-revenge" to "GF Revenge",
        "category/dare-dorm" to "Dare Dorm",
        "category/lil-humpers" to "Lil Humpers",
        "category/-round-asses" to "Round Asses",
        "category/bang-bus" to "Bang Bus",
        "category/ass-parade" to "Ass Parade",
        "category/public-bang" to "Public Bang",
        "category/fuck-team-five" to "Fuck Team Five",
        "category/blowjob-fridays" to "BlowJob Fridays",
        "category/brown-bunnies" to "Brown Bunnies",
        "category/big-tit-cream-pie" to "Big Tit Cream Pie",
        "category/bangbros-18" to "BangBros 18",
        "category/monsters-of-cock" to "Monsters of Cock",
        "category/momishorny" to "MomIsHorny",
        "category/my-dirty-maid" to "My Dirty Maid",
        "category/bang-pov" to "Bang POV",
        "category/bangbros-clips" to "Bangbros Clips",
        "category/fakehub-originals" to "Fakehub Originals",
        "category/fake-hostel" to "Fake Hostel",
        "category/public-agent" to "Public Agent",
        "category/fake-taxi" to "Fake Taxi",
        "category/fake-driving-school" to "Fake Driving School",
        "category/fake-agent" to "Fake Agent",
        "category/female-fake-taxi" to "Female Fake Taxi",
        "category/episodes" to "Episodes",
        "category/blockbuster" to "Blockbuster",
        "category/flixxx" to "Flixxx",
        "category/dp-parody" to "DP Parody",
        "category/bangbros-vault" to "Bangbros Vault",
        "category/my-friend-s-hot-mom" to "My Friend's Hot Mom",
        "category/look-at-her-now" to "Look At Her Now",
        "category/mrs-creampie" to "Mrs. Creampie",
        "category/my-daughter-s-hot-friend" to "My Daughter's Hot Friend",
        "category/neighbor-affair" to "Neighbor Affair",
        "category/my-girlfriend-s-busty-friend" to "My Girlfriend's Busty Friend",
        "category/fast-times" to "Fast Times",
        "category/my-girl-loves-anal" to "My Girl Loves Anal",
        "category/my-sister-s-hot-friend" to "My Sister's Hot Friend",
        "category/2-chicks-same-time" to "2 Chicks Same Time",
        "category/naughty-country-girls" to "Naughty Country Girls",
        "category/my-wife-s-hot-friend" to "My Wife's Hot Friend",
        "category/my-first-sex-teacher" to "My First Sex Teacher",
        "category/ass-masterpiece" to "Ass Masterpiece",
        "category/perfect-fucking-strangers" to "Perfect Fucking Strangers",
        "category/big-cock-bully" to "Big Cock Bully",
        "category/naughty-bookworms" to "Naughty Bookworms",
        "category/dirty-wives-club" to "Dirty Wives Club",
        "category/seduced-by-a-cougar" to "Seduced By A Cougar",
        "category/i-have-a-wife" to "I Have a Wife",
        "category/naughty-athletics" to "Naughty Athletics",
        "category/college-sugar-babes" to "College Sugar Babes",
        "category/naughty-office" to "Naughty Office",
        "category/american-daydreams" to "American Daydreams",
        "category/brazzers" to "Brazzers",
        "category/housewife-1-on-1" to "Housewife 1 on 1",
        "category/captain-stabbin" to "Captain Stabbin",
        "category/naughty-flipside" to "Naughty Flipside",
        "category/diary-of-a-milf" to "Diary of a Milf",
        "category/latin-adultery" to "Latin Adultery",
        "category/nubilefilms" to "NubileFilms",
        "category/asian-1-on-1" to "Asian 1 On 1",
        "category/diary-of-a-nanny" to "Diary of a Nanny",
        "category/naughty-rich-girls" to "Naughty Rich Girls",
        "category/my-naughty-latin-maid" to "My Naughty Latin Maid",
        "category/gf-leaks" to "GF Leaks",
        "category/lpi" to "LPI",
        "category/rk-shorts" to "RK Shorts",
        "category/money-talks" to "Money Talks",
        "category/hot-girls-game" to "Hot Girls Game",
        "category/work-me-harder" to "Work Me Harder",
        "category/dangerous-dongs" to "Dangerous Dongs",
        "category/in-the-vip" to "In the VIP",
        "category/thundercock" to "Thundercock",
        "category/my-dad-s-hot-girlfriend" to "My Dad's Hot Girlfriend",
        "category/naughty-america" to "Naughty America",
        "category/tonight-s-girlfriend" to "Tonight's Girlfriend",
        "category/after-school" to "After School",
        "category/he-s-got-rizz" to "He's Got Rizz",
        "category/wives-on-vacation" to "Wives on Vacation",
        "category/my-friend-s-hot-girl" to "My Friend's Hot Girl",
        "category/my-naughty-massage" to "My Naughty Massage",
        "category/let-s-post-it" to "Let's Post It",
        "category/fake-college" to "Fake College"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (request.data == "premium-porn-hd") {
            "$mainUrl/premium-porn-hd/page-$page"
        } else {
            if (page == 1) "$mainUrl/${request.data}" else "$mainUrl/${request.data}/page-$page"
        }

        val document = app.get(url, headers = defaultHeaders).document
        val home = document.select("div.movies-list div.ml-item").mapNotNull {
            it.toSearchResult()
        }

        val hasNext = document.select("ul.pagination a[href*=page-${page + 1}]").isNotEmpty()

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = home,
                isHorizontalImages = true
            ),
            hasNext = hasNext
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a.ml-mask") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null
        val title = this.selectFirst("span.mli-info h2")?.text()?.trim()
            ?: anchor.attr("title").trim()

        if (title.isBlank()) return null

        val img = this.selectFirst("img.mli-thumb, img.lazy")
        val rawPoster = img?.attr("data-original")
            ?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: img?.attr("src")
                ?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val qualityText = this.selectFirst("span.mli-quality")?.text()?.trim()

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.posterHeaders = defaultHeaders
            this.quality = getQualityFromString(qualityText)
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val formattedQuery = query.trim().replace(" ", "-")
        val document = app.get("$mainUrl/search/$formattedQuery", headers = defaultHeaders).document
        return document.select("div.movies-list div.ml-item").mapNotNull {
            it.toSearchResult()
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url, headers = defaultHeaders).document

        val title = document.selectFirst("div.mvic-desc h3, h1")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null

        val rawPoster = document.selectFirst("meta[property=og:image]")
            ?.attr("content")
            ?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: document.selectFirst("div.mvic-thumb img, img.mli-thumb")?.let { img ->
                img.attr("data-original").takeIf { it.isNotBlank() && !it.startsWith("data:") }
                    ?: img.attr("src").takeIf { it.isNotBlank() && !it.startsWith("data:") }
            }
        val poster = fixUrlNull(rawPoster)

        val description = document.selectFirst("div.mvic-desc div.desc, meta[name=description]")
            ?.let { it.attr("content").ifBlank { it.text() } }
            ?.trim()

        val tags = document.select("div.mvici-left a[href*=/category/], div.mvici-left a[href*=/studio/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }

        val recommendations = document.select("div.mlw-related div.ml-item, div.movies-list div.ml-item")
            .mapNotNull { it.toSearchResult() }
            .filter { it.url != url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.posterHeaders = defaultHeaders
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
        val document = app.get(data, headers = defaultHeaders).document
        val foundLinks = mutableSetOf<String>()
        val streamHeaders = mapOf(
            "Referer" to "$mainUrl/",
            "Origin" to mainUrl
        )

        val ignoreKeywords = listOf("vidthumb", "preview", "trafficdeposit", "tsyndicate", "/ads")
        fun String.isValidMediaLink(): Boolean {
            val lower = this.lowercase()
            return ignoreKeywords.none { lower.contains(it) }
        }

        // 1. Direct HTML5 video tags (blob: URLs skip karein)
        document.select("video source[src], video[src]").forEach { video ->
            val src = video.attr("src")
            if (src.isNotBlank() && !src.startsWith("blob:") && src.isValidMediaLink()) {
                foundLinks.add(fixUrl(src))
            }
        }

        // 2. Scripts scan (JWPlayer setup / packed JS)
        val m3u8Regex = Regex("""(https?:)?//[^\s"'<>\\]+\.m3u8[^\s"'<>\\]*""", RegexOption.IGNORE_CASE)
        val mp4Regex = Regex("""(https?:)?//[^\s"'<>\\]+\.mp4[^\s"'<>\\]*""", RegexOption.IGNORE_CASE)
        val fileRegex = Regex("""(?:file|src|url)\s*[:=]\s*["']((?:https?:)?//[^"']+)["']""", RegexOption.IGNORE_CASE)

        document.select("script").forEach { script ->
            var scriptData = script.data()
            if (scriptData.isBlank()) return@forEach

            if (scriptData.contains("eval(function(p,a,c,k,e,d)")) {
                scriptData = getAndUnpack(scriptData)
            }

            m3u8Regex.findAll(scriptData).forEach { match ->
                val url = match.value.replace("\\/", "/")
                if (url.isValidMediaLink()) foundLinks.add(fixUrl(url))
            }

            mp4Regex.findAll(scriptData).forEach { match ->
                val url = match.value.replace("\\/", "/")
                if (url.isValidMediaLink()) foundLinks.add(fixUrl(url))
            }

            fileRegex.findAll(scriptData).forEach { match ->
                val rawUrl = match.groupValues[1].replace("\\/", "/")
                val lower = rawUrl.lowercase()
                if ((lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains("embed")) && rawUrl.isValidMediaLink()) {
                    foundLinks.add(fixUrl(rawUrl))
                }
            }
        }

        // 3. Iframes & server buttons (LuluStream, DoodStream, etc.)
        document.select("iframe").forEach { iframe ->
            val src = iframe.attr("src").ifBlank { iframe.attr("data-src") }
            if (src.isNotBlank() && src.isValidMediaLink()) {
                foundLinks.add(fixUrl(src))
            }
        }

        document.select("div.les-content a, a.btn-eps, a[data-embed], a[data-video], a[data-src]").forEach { el ->
            val embed = el.attr("data-embed")
                .ifBlank { el.attr("data-video") }
                .ifBlank { el.attr("data-src") }
                .ifBlank { el.attr("href") }
            if ((embed.startsWith("http") || embed.startsWith("//")) && embed.isValidMediaLink()) {
                foundLinks.add(fixUrl(embed))
            }
        }

        // Emit collected links
        var hasLinks = false
        foundLinks.forEach { link ->
            when {
                link.contains(".m3u8", ignoreCase = true) -> {
                    M3u8Helper.generateM3u8(
                        source = this.name,
                        streamUrl = link,
                        referer = "$mainUrl/",
                        headers = streamHeaders
                    ).forEach(callback)
                    hasLinks = true
                }
                link.contains(".mp4", ignoreCase = true) -> {
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name = this.name,
                            url = link,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = "$mainUrl/"
                            this.headers = streamHeaders
                        }
                    )
                    hasLinks = true
                }
                else -> {
                    if (loadExtractor(link, "$mainUrl/", subtitleCallback, callback)) {
                        hasLinks = true
                    }
                }
            }
        }

        if (hasLinks) return true

        // 4. Fallback: WebViewResolver for dynamic JS / blob: JWPlayer streams
        val resolver = WebViewResolver(
            interceptUrl = Regex(
                """^https?://(?!.*(?:vidthumb|preview|trafficdeposit|tsyndicate)).*\.(m3u8|mp4)(\?.*)?$""",
                RegexOption.IGNORE_CASE
            ),
            script = """
                setTimeout(function() {
                    var btn = document.getElementById('close-and-play');
                    if (btn) btn.click();
                }, 1500);
            """.trimIndent(),
            timeout = 15_000L
        )

        val resolvedUrl = app.get(data, headers = defaultHeaders, interceptor = resolver).url
        if (resolvedUrl.contains(".m3u8", ignoreCase = true)) {
            M3u8Helper.generateM3u8(
                source = this.name,
                streamUrl = resolvedUrl,
                referer = "$mainUrl/",
                headers = streamHeaders
            ).forEach(callback)
            return true
        }

        if (resolvedUrl.contains(".mp4", ignoreCase = true) && resolvedUrl.isValidMediaLink()) {
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = resolvedUrl,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.headers = streamHeaders
                }
            )
            return true
        }

        return false
    }
}

