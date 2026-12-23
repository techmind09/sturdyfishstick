package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.loadExtractor
import com.lagradost.cloudstream3.utils.newExtractorLink
import android.util.Base64
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLEncoder

class PornHD3xProvider : MainAPI() {
    override var mainUrl = "https://www9.pornhd3x.tv"
    override var name = "PornHD3x"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW)

    companion object {
        private const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val BLOCKED_HOST_KEYWORDS = listOf(
            "trafficdeposit.com",
            "flixcdn.com",
            "tsyndicate.com",
            "doubleclick.net",
            "exoclick.com",
            "juicyads.",
            "vidthumb",
            "outstream",
            "jwpcdn.com",
            "cloudflareinsights.com",
            "googletagmanager.com",
            "mc.yandex.ru",
            "facebook.net"
        )
    }

    override val mainPage = mainPageOf(
        "$mainUrl/category/don-t-break-me" to "Don't Break Me",
        "$mainUrl/category/pervs-on-patrol" to "Pervs On Patrol",
        "$mainUrl/category/dirty-masseur" to "Dirty Masseur",
        "$mainUrl/category/brazzers-en-espanol" to "Brazzers en Español",
        "$mainUrl/category/i-know-that-girl" to "I Know That Girl",
        "$mainUrl/category/rk-prime" to "RK Prime",
        "$mainUrl/category/first-time-auditions" to "First Time Auditions",
        "$mainUrl/category/big-naturals" to "Big Naturals",
        "$mainUrl/category/stranded-teens" to "Stranded Teens",
        "$mainUrl/category/mike-s-apartment" to "Mike's Apartment",
        "$mainUrl/category/happy-tugs" to "Happy Tugs",
        "$mainUrl/category/hot-and-mean" to "Hot And Mean",
        "$mainUrl/category/girls-gone-pink" to "Girls Gone Pink",
        "$mainUrl/category/moms-lick-teens" to "Moms Lick Teens",
        "$mainUrl/category/teens-like-it-big" to "Teens Like It Big",
        "$mainUrl/category/share-my-bf" to "Share My BF",
        "$mainUrl/category/zz-series" to "ZZ Series",
        "$mainUrl/category/moms-bang-teens" to "Moms Bang Teens",
        "$mainUrl/category/milf-hunter" to "Milf Hunter",
        "$mainUrl/category/mommy-got-boobs" to "Mommy Got Boobs",
        "$mainUrl/category/street-blowjobs" to "Street BlowJobs",
        "$mainUrl/category/big-wet-butts" to "Big Wet Butts",
        "$mainUrl/category/latina-sex-tapes" to "Latina Sex Tapes",
        "$mainUrl/category/sneaky-sex" to "Sneaky Sex",
        "$mainUrl/category/teens-love-huge-cocks" to "Teens Love Huge Cocks",
        "$mainUrl/category/round-and-brown" to "Round and Brown",
        "$mainUrl/category/brazzers-exxtra" to "Brazzers Exxtra",
        "$mainUrl/category/public-pickups" to "Public Pickups",
        "$mainUrl/category/doctor-adventures" to "Doctor Adventures",
        "$mainUrl/category/8th-street-latinas" to "8th Street Latinas",
        "$mainUrl/category/euro-sex-parties" to "Euro Sex Parties",
        "$mainUrl/category/lets-try-anal" to "Lets Try Anal",
        "$mainUrl/category/real-wife-stories" to "Real Wife Stories",
        "$mainUrl/category/we-live-together" to "We Live Together",
        "$mainUrl/category/big-tits-at-school" to "Big Tits at School",
        "$mainUrl/category/monster-curves" to "Monster Curves",
        "$mainUrl/category/pure-18" to "Pure 18",
        "$mainUrl/category/ebony-sex-tapes" to "Ebony Sex Tapes",
        "$mainUrl/category/baby-got-boobs" to "Baby Got Boobs",
        "$mainUrl/category/big-butts-like-it-big" to "Big Butts Like It Big",
        "$mainUrl/category/pornstars-like-it-big" to "Pornstars Like it Big",
        "$mainUrl/category/milfs-like-it-big" to "Milfs Like it Big",
        "$mainUrl/category/day-with-a-pornstar" to "Day With A Pornstar",
        "$mainUrl/category/moms-in-control" to "Moms in control",
        "$mainUrl/category/big-tits-at-work" to "Big Tits at Work",
        "$mainUrl/category/cum-fiesta" to "Cum Fiesta",
        "$mainUrl/category/mofos-b-sides" to "Mofos B Sides",
        "$mainUrl/category/big-tits-boss" to "Big Tits Boss",
        "$mainUrl/category/brazzers-live" to "Brazzers Live",
        "$mainUrl/category/big-tits-in-sports" to "Big Tits In Sports",
        "$mainUrl/category/wife" to "Wife",
        "$mainUrl/category/bad-girl" to "Bad Girl",
        "$mainUrl/category/sister-s-friend" to "Sister's Friend",
        "$mainUrl/category/friend-s-girlfriend" to "Friend's Girlfriend",
        "$mainUrl/category/girlfriend" to "Girlfriend",
        "$mainUrl/category/boss-s-wife" to "Boss's Wife",
        "$mainUrl/category/boss" to "Boss",
        "$mainUrl/category/cougar" to "Cougar",
        "$mainUrl/category/friend-s-mom" to "Friend's Mom",
        "$mainUrl/category/porn-star" to "Porn Star",
        "$mainUrl/category/professor" to "Professor",
        "$mainUrl/category/girlfriend-s-friend" to "Girlfriend's Friend",
        "$mainUrl/category/mofos-lab" to "MOFOS Lab",
        "$mainUrl/category/reckless-in-miami" to "Reckless in Miami",
        "$mainUrl/category/crazy-asian-gfs" to "Crazy Asian GFs",
        "$mainUrl/category/crazy-college-gfs" to "Crazy College GFs",
        "$mainUrl/category/gf-revenge" to "GF Revenge",
        "$mainUrl/category/dare-dorm" to "Dare Dorm",
        "$mainUrl/category/lil-humpers" to "Lil Humpers",
        "$mainUrl/category/-round-asses" to "Round Asses",
        "$mainUrl/category/bang-bus" to "Bang Bus",
        "$mainUrl/category/ass-parade" to "Ass Parade",
        "$mainUrl/category/public-bang" to "Public Bang",
        "$mainUrl/category/fuck-team-five" to "Fuck Team Five",
        "$mainUrl/category/blowjob-fridays" to "BlowJob Fridays",
        "$mainUrl/category/brown-bunnies" to "Brown Bunnies",
        "$mainUrl/category/big-tit-cream-pie" to "Big Tit Cream Pie",
        "$mainUrl/category/bangbros-18" to "BangBros 18",
        "$mainUrl/category/monsters-of-cock" to "Monsters of Cock",
        "$mainUrl/category/momishorny" to "MomIsHorny",
        "$mainUrl/category/my-dirty-maid" to "My Dirty Maid",
        "$mainUrl/category/bang-pov" to "Bang POV",
        "$mainUrl/category/bangbros-clips" to "Bangbros Clips",
        "$mainUrl/category/fakehub-originals" to "Fakehub Originals",
        "$mainUrl/category/fake-hostel" to "Fake Hostel",
        "$mainUrl/category/public-agent" to "Public Agent",
        "$mainUrl/category/fake-taxi" to "Fake Taxi",
        "$mainUrl/category/fake-driving-school" to "Fake Driving School",
        "$mainUrl/category/fake-agent" to "Fake Agent",
        "$mainUrl/category/female-fake-taxi" to "Female Fake Taxi",
        "$mainUrl/category/episodes" to "Episodes",
        "$mainUrl/category/blockbuster" to "Blockbuster",
        "$mainUrl/category/flixxx" to "Flixxx",
        "$mainUrl/category/dp-parody" to "DP Parody",
        "$mainUrl/category/bangbros-vault" to "Bangbros Vault",
        "$mainUrl/category/my-friend-s-hot-mom" to "My Friend's Hot Mom",
        "$mainUrl/category/look-at-her-now" to "Look At Her Now",
        "$mainUrl/category/mrs-creampie" to "Mrs. Creampie",
        "$mainUrl/category/my-daughter-s-hot-friend" to "My Daughter's Hot Friend",
        "$mainUrl/category/neighbor-affair" to "Neighbor Affair",
        "$mainUrl/category/my-girlfriend-s-busty-friend" to "My Girlfriend's Busty Friend",
        "$mainUrl/category/fast-times" to "Fast Times",
        "$mainUrl/category/my-girl-loves-anal" to "My Girl Loves Anal",
        "$mainUrl/category/my-sister-s-hot-friend" to "My Sister's Hot Friend",
        "$mainUrl/category/2-chicks-same-time" to "2 Chicks Same Time",
        "$mainUrl/category/naughty-country-girls" to "Naughty Country Girls",
        "$mainUrl/category/my-wife-s-hot-friend" to "My Wife's Hot Friend",
        "$mainUrl/category/my-first-sex-teacher" to "My First Sex Teacher",
        "$mainUrl/category/ass-masterpiece" to "Ass Masterpiece",
        "$mainUrl/category/perfect-fucking-strangers" to "Perfect Fucking Strangers",
        "$mainUrl/category/big-cock-bully" to "Big Cock Bully",
        "$mainUrl/category/naughty-bookworms" to "Naughty Bookworms",
        "$mainUrl/category/dirty-wives-club" to "Dirty Wives Club",
        "$mainUrl/category/seduced-by-a-cougar" to "Seduced By A Cougar",
        "$mainUrl/category/i-have-a-wife" to "I Have a Wife",
        "$mainUrl/category/naughty-athletics" to "Naughty Athletics",
        "$mainUrl/category/college-sugar-babes" to "College Sugar Babes",
        "$mainUrl/category/naughty-office" to "Naughty Office",
        "$mainUrl/category/american-daydreams" to "American Daydreams",
        "$mainUrl/category/brazzers" to "Brazzers",
        "$mainUrl/category/housewife-1-on-1" to "Housewife 1 on 1",
        "$mainUrl/category/captain-stabbin" to "Captain Stabbin",
        "$mainUrl/category/naughty-flipside" to "Naughty Flipside",
        "$mainUrl/category/diary-of-a-milf" to "Diary of a Milf",
        "$mainUrl/category/latin-adultery" to "Latin Adultery",
        "$mainUrl/category/nubilefilms" to "NubileFilms",
        "$mainUrl/category/asian-1-on-1" to "Asian 1 On 1",
        "$mainUrl/category/diary-of-a-nanny" to "Diary of a Nanny",
        "$mainUrl/category/naughty-rich-girls" to "Naughty Rich Girls",
        "$mainUrl/category/my-naughty-latin-maid" to "My Naughty Latin Maid",
        "$mainUrl/category/gf-leaks" to "GF Leaks",
        "$mainUrl/category/lpi" to "lpi",
        "$mainUrl/category/rk-shorts" to "RK Shorts",
        "$mainUrl/category/money-talks" to "Money Talks",
        "$mainUrl/category/hot-girls-game" to "Hot Girls Game",
        "$mainUrl/category/work-me-harder" to "Work Me Harder",
        "$mainUrl/category/dangerous-dongs" to "Dangerous Dongs",
        "$mainUrl/category/in-the-vip" to "In the VIP",
        "$mainUrl/category/thundercock" to "Thundercock",
        "$mainUrl/category/my-dad-s-hot-girlfriend" to "My Dad's Hot Girlfriend",
        "$mainUrl/category/naughty-america" to "Naughty America",
        "$mainUrl/category/tonight-s-girlfriend" to "Tonight's Girlfriend",
        "$mainUrl/category/after-school" to "After School",
        "$mainUrl/category/he-s-got-rizz" to "He's Got Rizz",
        "$mainUrl/category/wives-on-vacation" to "Wives on Vacation",
        "$mainUrl/category/my-friend-s-hot-girl" to "My Friend's Hot Girl",
        "$mainUrl/category/my-naughty-massage" to "My Naughty Massage",
        "$mainUrl/category/let-s-post-it" to "Let's Post It",
        "$mainUrl/category/fake-college" to "Fake College"
    )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val url = when {
            page == 1 && request.data.endsWith("/premium-porn-hd") -> "$mainUrl/"
            page == 1 -> request.data
            else -> "${request.data}/page-$page"
        }

        val document = app.get(
            url,
            referer = "$mainUrl/",
            headers = mapOf("User-Agent" to CHROME_UA)
        ).document
        val items = document.select("div.movies-list > div.ml-item")
            .mapNotNull { it.toSearchResponse() }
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

    private fun Element.toSearchResponse(): SearchResponse? {
        // Only match native cards (a.ml-mask), skipping injected ad blocks (.porn-videos-ads / a.ml-mask1)
        val anchor = selectFirst("a.ml-mask") ?: return null
        val href = fixUrlNull(anchor.attr("href")) ?: return null
        if (href.contains("pornhd4k.net") || href.contains("javfun.me") || href.contains("pornhouse.me")) {
            return null
        }

        val title = anchor.attr("title").trim().ifEmpty {
            anchor.selectFirst("span.mli-info h2")?.text()?.trim() ?: return null
        }

        val imgEl = anchor.selectFirst("img")
        val rawPoster = imgEl?.attr("data-original")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
            ?: imgEl?.attr("src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
        val posterUrl = fixUrlNull(rawPoster)

        val qualityText = anchor.selectFirst("span.mli-quality")?.text()?.trim()

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality = getQualityFromString(qualityText)
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val results = mutableListOf<SearchResponse>()

        for (page in 1..2) {
            val searchUrl = if (page == 1) {
                "$mainUrl/search/$encoded"
            } else {
                "$mainUrl/search/$encoded/page-$page"
            }

            val document = app.get(
                searchUrl,
                referer = "$mainUrl/",
                headers = mapOf("User-Agent" to CHROME_UA)
            ).document
            val pageItems = document.select("div.movies-list > div.ml-item")
                .mapNotNull { it.toSearchResponse() }
            if (pageItems.isEmpty()) break
            results.addAll(pageItems)
        }

        return results.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(
            url,
            referer = "$mainUrl/",
            headers = mapOf("User-Agent" to CHROME_UA)
        ).document

        val title = document.selectFirst("div.mvic-desc h3")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: return null

        val styleAttr = document.selectFirst("div.mvic-thumb")?.attr("style").orEmpty()
        val stylePoster = Regex("""url\(['"]?([^'")]+)['"]?\)""")
            .find(styleAttr)?.groupValues?.getOrNull(1)
        val metaPoster = document.selectFirst("meta[property=og:image]")?.attr("content")
        val poster = fixUrlNull(stylePoster ?: metaPoster)

        val plot = document.selectFirst("div.mvic-desc div.desc")?.text()?.trim()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        val tags = document.select("div.mvici-left p a, div#mv-keywords a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val recommendations = document.select("div.mlw-related div.movies-list > div.ml-item")
            .mapNotNull { it.toSearchResponse() }
            .distinctBy { it.url }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = tags
            this.recommendations = recommendations
        }
    }

    private fun unescapeUrl(raw: String): String {
        return raw.trim()
            .replace("\\/", "/")
            .replace("\\u002F", "/")
            .replace("\\u002f", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
            .replace("\\u003d", "=")
            .replace("\\u003F", "?")
            .replace("\\u003f", "?")
            .replace("&amp;", "&")
    }

    private fun resolveAgainst(rawUrl: String, baseOrigin: String): String {
        val trimmed = unescapeUrl(rawUrl)
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${baseOrigin.trimEnd('/')}$trimmed"
            else -> "${baseOrigin.trimEnd('/')}/$trimmed"
        }
    }

    private fun isBlockedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return BLOCKED_HOST_KEYWORDS.any { lower.contains(it) }
    }

    private fun getHost(url: String): String? = runCatching {
        URI(url).host?.lowercase()
    }.getOrNull()

    private fun getOrigin(url: String): String? = runCatching {
        val uri = URI(url)
        if (uri.scheme != null && uri.host != null) "${uri.scheme}://${uri.host}" else null
    }.getOrNull()

    private fun sameSiteDomain(urlA: String, urlB: String): Boolean {
        val hostA = getHost(urlA) ?: return false
        val hostB = getHost(urlB) ?: return false
        if (hostA == hostB) return true
        val rootA = hostA.split(".").takeLast(2).joinToString(".")
        val rootB = hostB.split(".").takeLast(2).joinToString(".")
        return rootA.isNotBlank() && rootA == rootB
    }

    private fun resolveQuality(labelHint: String?): Int {
        if (labelHint.isNullOrBlank()) return Qualities.P720.value
        val lower = labelHint.lowercase()

        Regex("""\b(\d{3,4})p\b""")
            .find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 144..4320 }
            ?.let { return it }

        return when {
            lower.contains("2160") || lower.contains("4k") || lower.contains("uhd") -> Qualities.P2160.value
            lower.contains("1440") || lower.contains("2k") || lower.contains("qhd") -> Qualities.P1440.value
            lower.contains("1080") || lower.contains("fhd") || lower.contains("full hd") -> Qualities.P1080.value
            lower.contains("720") || lower.contains("hd") -> Qualities.P720.value
            lower.contains("480") || lower.contains("sd") -> Qualities.P480.value
            lower.contains("360") -> Qualities.P360.value
            lower.contains("240") -> Qualities.P240.value
            else -> Qualities.P720.value
        }
    }

    private data class PlaylistSourceEntry(
        val file: String,
        val label: String?
    )

    /**
     * Parses the site's JSON response even when served with Content-Type: text/html
     * and leading blank lines, intentionally ignoring misleading "type":"video/mp4" on .m3u8 files.
     * Example:
     * {"playlist":[{"image":"...","sources":[{"file":"https://.../u8lmahqjne.m3u8?...","type":"video/mp4","label":"720p","default":"true"}],"tracks":null}],"embed":false}
     */
    private fun extractPlaylistSources(body: String): List<PlaylistSourceEntry> {
        val jsonStart = body.indexOf('{')
        if (jsonStart < 0) return emptyList()
        val jsonText = body.substring(jsonStart).trim()

        val sourceObjectRegex = Regex("""\{[^{}]*["]file["]\s*:\s*["][^"]+["][^{}]*\}""")
        val fileFieldRegex = Regex("""["]file["]\s*:\s*["]([^"]+)["]""")
        val labelFieldRegex = Regex("""["]label["]\s*:\s*["]([^"]+)["]""")

        val results = mutableListOf<PlaylistSourceEntry>()
        sourceObjectRegex.findAll(jsonText).forEach { match ->
            val obj = match.value
            val file = fileFieldRegex.find(obj)?.groupValues?.getOrNull(1)?.let(::unescapeUrl)
            if (!file.isNullOrBlank()) {
                val label = labelFieldRegex.find(obj)?.groupValues?.getOrNull(1)?.trim()
                results.add(PlaylistSourceEntry(file = file, label = label))
            }
        }
        return results
    }

    private fun looksLikeErrorBody(prefix: String, contentType: String): Boolean {
        val ct = contentType.lowercase()
        if (ct.contains("text/html") || ct.contains("application/json")) return true
        val trimmed = prefix.trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
        if (trimmed.isEmpty()) return true
        return trimmed.startsWith("<!doc") ||
            trimmed.startsWith("<html") ||
            trimmed.startsWith("<head") ||
            trimmed.startsWith("<script") ||
            trimmed.startsWith("<?xml") ||
            trimmed.startsWith("{")
    }

    private data class HlsSegmentCheck(
        val totalSegments: Int,
        val validCount: Int,
        val invalidCount: Int
    )

    private fun extractM3u8Segments(playlistText: String, baseUrl: String): List<String> {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        return playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                when {
                    line.startsWith("http://") || line.startsWith("https://") -> line
                    line.startsWith("//") -> "https:$line"
                    baseUri != null -> runCatching { baseUri.resolve(line).toString() }.getOrElse { line }
                    else -> line
                }
            }
            .toList()
    }

    private suspend fun verifyHlsPlaylistSegments(
        playlistUrl: String,
        referer: String,
        headers: Map<String, String>
    ): HlsSegmentCheck? {
        val text = runCatching {
            app.get(playlistUrl, referer = referer.ifBlank { null }, headers = headers).text
        }.getOrNull() ?: return null
        if (!text.trimStart().startsWith("#EXTM3U")) return null

        val segs = extractM3u8Segments(text, playlistUrl)
        if (segs.isEmpty()) return null

        // Sample start, mid, and end segments (fast check so ExoPlayer doesn't hit 3001 mid-video)
        val indices = buildList {
            add(0)
            if (segs.size > 2) add(segs.size / 2)
            if (segs.size > 1) add(segs.lastIndex)
        }.distinct()

        var valid = 0
        var invalid = 0
        for (idx in indices) {
            val segUrl = segs[idx]
            val ok = runCatching {
                val res = app.get(
                    url = segUrl,
                    referer = referer.ifBlank { null },
                    headers = headers + ("Range" to "bytes=0-187")
                )
                res.okhttpResponse.use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val body = resp.peekBody(256L).bytes()
                    if (body.isEmpty()) return@use false
                    val headText = String(body.take(32).toByteArray()).trimStart().lowercase()
                    if (headText.startsWith("<!doc") || headText.startsWith("<html") || headText.startsWith("{")) {
                        return@use false
                    }
                    // MPEG-TS sync byte (0x47) or fMP4 box ('ftyp' / 'moof' / 'styp')
                    val hasTsSync = body[0] == 0x47.toByte()
                    val hasMp4Box = body.size >= 8 && (
                        (body[4] == 'f'.code.toByte() && body[5] == 't'.code.toByte() && body[6] == 'y'.code.toByte() && body[7] == 'p'.code.toByte()) ||
                        (body[4] == 'm'.code.toByte() && body[5] == 'o'.code.toByte() && body[6] == 'o'.code.toByte() && body[7] == 'f'.code.toByte()) ||
                        (body[4] == 's'.code.toByte() && body[5] == 't'.code.toByte() && body[6] == 'y'.code.toByte() && body[7] == 'p'.code.toByte())
                    )
                    hasTsSync || hasMp4Box || body.size >= 188
                }
            }.getOrDefault(false)
            if (ok) valid++ else invalid++
        }
        return HlsSegmentCheck(segs.size, valid, invalid)
    }

    private fun buildDirectDataUri(hlsUrl: String, headers: Map<String, String>): String? {
        return runCatching {
            val encodedHeaders = headers.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
                val ek = k.replace("\\", "\\\\").replace("\"", "\\\"")
                val ev = v.replace("\\", "\\\\").replace("\"", "\\\"")
                "\"$ek\":\"$ev\""
            }
            val eUrl = hlsUrl.replace("\\", "\\\\").replace("\"", "\\\"")
            val payload = "{\"url\":\"$eUrl\",\"headers\":$encodedHeaders}"
            "data:application/json;base64," + Base64.encodeToString(
                payload.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
        }.getOrNull()
    }

    private data class ProbeResult(
        val url: String,
        val isHls: Boolean,
        val isMasterPlaylist: Boolean,
        val referer: String,
        val headers: Map<String, String>
    )

    /**
     * Probes stream URL with three header profiles (no-referrer first to match
     * <meta name="referrer" content="no-referrer">, then origin-only referer, then
     * full page referer + Origin). Avoids leaking pornhd3x.tv cookies to third-party CDNs
     * like backup.cdnamz.me. Detects HLS from actual #EXTM3U body rather than JSON "type".
     */
    private suspend fun probeStream(
        url: String,
        refererUrl: String,
        cookieHeader: String? = null
    ): ProbeResult? {
        val origin = getOrigin(refererUrl)
        val isProbablyHls = url.contains(".m3u8", ignoreCase = true)

        val baseHeaders = mutableMapOf(
            "User-Agent" to CHROME_UA,
            "Accept" to "*/*"
        )
        if (!cookieHeader.isNullOrBlank() && sameSiteDomain(url, refererUrl)) {
            baseHeaders["Cookie"] = cookieHeader
        }

        val withOriginHeaders = baseHeaders.toMutableMap().apply {
            if (!origin.isNullOrBlank()) put("Origin", origin)
        }

        val profiles = buildList {
            add("" to baseHeaders.toMap())
            if (!origin.isNullOrBlank()) {
                add("$origin/" to baseHeaders.toMap())
                add(refererUrl to withOriginHeaders.toMap())
            } else {
                add(refererUrl to baseHeaders.toMap())
            }
        }

        for ((candidateRef, candidateHeaders) in profiles) {
            val probeHeaders = if (isProbablyHls) {
                candidateHeaders
            } else {
                candidateHeaders + ("Range" to "bytes=0-1023")
            }

            val result = runCatching {
                val res = app.get(
                    url = url,
                    referer = candidateRef.ifBlank { null },
                    headers = probeHeaders
                )
                res.okhttpResponse.use { ok ->
                    if (!ok.isSuccessful) return@use null
                    val contentType = ok.header("Content-Type").orEmpty()
                    val ctLower = contentType.lowercase()
                    val peekLimit = if (isProbablyHls || ctLower.contains("mpegurl")) 65_536L else 1_024L
                    val peek = ok.peekBody(peekLimit).string()
                    val trimmed = peek.trimStart('\uFEFF', ' ', '\t', '\r', '\n')

                    val detectedHls = trimmed.startsWith("#EXTM3U")
                    if (detectedHls) {
                        val isMaster = peek.contains("#EXT-X-STREAM-INF", ignoreCase = true)
                        return@use ProbeResult(
                            url = ok.request.url.toString().ifBlank { url },
                            isHls = true,
                            isMasterPlaylist = isMaster,
                            referer = candidateRef,
                            headers = candidateHeaders
                        )
                    }

                    // If URL claimed .m3u8 or mpegurl but body is not #EXTM3U, skip to avoid 3001
                    if (isProbablyHls || ctLower.contains("mpegurl")) return@use null

                    // Reject HTML/JSON/XML/empty responses that cause ERROR_CODE_PARSING_CONTAINER_MALFORMED (3001)
                    if (looksLikeErrorBody(peek, contentType)) return@use null

                    // Skip tiny non-video stubs when total size is known
                    val contentRange = ok.header("Content-Range").orEmpty()
                    val totalSize = Regex("""/(\d+)$""").find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (totalSize != null && totalSize in 1L..49_999L) return@use null

                    ProbeResult(
                        url = ok.request.url.toString().ifBlank { url },
                        isHls = false,
                        isMasterPlaylist = false,
                        referer = candidateRef,
                        headers = candidateHeaders
                    )
                }
            }.getOrNull()

            if (result != null) return result
        }

        return null
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var foundLinks = false
        val seenUrls = mutableSetOf<String>()

        val pageResponse = app.get(
            data,
            referer = "$mainUrl/",
            headers = mapOf("User-Agent" to CHROME_UA)
        )
        val effectivePageUrl = pageResponse.url.ifBlank { data }
        val pageOrigin = getOrigin(effectivePageUrl) ?: mainUrl
        val document = pageResponse.document
        val pageCookies = pageResponse.cookies.takeIf { it.isNotEmpty() }
            ?.entries?.joinToString("; ") { "${it.key}=${it.value}" }

        suspend fun emitStream(
            rawUrl: String,
            label: String = name,
            qualityHint: String? = null,
            refererUrl: String = effectivePageUrl,
            cookieHeader: String? = pageCookies,
            forceProbe: Boolean = false
        ) {
            val cleanUrl = resolveAgainst(rawUrl, pageOrigin)
            if (cleanUrl.isBlank() || cleanUrl.startsWith("blob:") || isBlockedUrl(cleanUrl)) return
            if (!seenUrls.add(cleanUrl)) return

            val looksLikeMedia = forceProbe ||
                cleanUrl.contains(".m3u8", ignoreCase = true) ||
                cleanUrl.contains(".mp4", ignoreCase = true)

            if (looksLikeMedia) {
                val probe = probeStream(cleanUrl, refererUrl, cookieHeader) ?: return
                val fallbackQuality = resolveQuality(qualityHint)

                if (probe.isHls) {
                    val m3u8Headers = probe.headers.toMutableMap().apply {
                        if (probe.referer.isNotBlank()) put("Referer", probe.referer)
                    }
                    val segCheck = verifyHlsPlaylistSegments(probe.url, probe.referer, m3u8Headers)
                    val linkLabel = if (!qualityHint.isNullOrBlank()) "$label $qualityHint" else label

                    if (probe.isMasterPlaylist) {
                        val m3u8Links = runCatching {
                            M3u8Helper.generateM3u8(
                                source = label,
                                streamUrl = probe.url,
                                referer = probe.referer,
                                headers = m3u8Headers
                            )
                        }.getOrDefault(emptyList())

                        if (m3u8Links.isNotEmpty()) {
                            m3u8Links.forEach { link ->
                                callback.invoke(link)
                                foundLinks = true
                            }
                            return
                        }
                    }

                    // Single-variant media playlist (e.g. backup.cdnamz.me u8lmahqjne.m3u8)
                    callback.invoke(
                        newExtractorLink(
                            source = label,
                            name = if (segCheck != null && segCheck.invalidCount > 0) "$linkLabel (HLS-Check)" else linkLabel,
                            url = probe.url,
                            type = ExtractorLinkType.M3U8
                        ) {
                            this.referer = probe.referer
                            this.headers = probe.headers
                            this.quality = fallbackQuality
                        }
                    )
                    foundLinks = true
                } else {
                    callback.invoke(
                        newExtractorLink(
                            source = label,
                            name = if (!qualityHint.isNullOrBlank()) "$label $qualityHint" else label,
                            url = probe.url,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = probe.referer
                            this.headers = probe.headers
                            this.quality = fallbackQuality
                        }
                    )
                    foundLinks = true
                }
            } else {
                if (runCatching { loadExtractor(cleanUrl, refererUrl, subtitleCallback, callback) }.getOrDefault(false)) {
                    foundLinks = true
                }
            }
        }

        // 1. Check direct iframe embed if already populated
        val iframeSrc = document.selectFirst("#iframe-embed")?.attr("src")?.trim().orEmpty()
        if (iframeSrc.isNotBlank()) {
            emitStream(iframeSrc, "$name Embed")
        }

        // 2. Extract movie UUID and server IDs (#uuid / var movie / #list-eps)
        val movieId = document.selectFirst("#uuid")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }
            ?: Regex("""id\s*:\s*["']([A-Za-z0-9_-]+)["']""").find(document.html())?.groupValues?.getOrNull(1)

        val serverIds = document.select("#list-eps a.btn-eps")
            .mapNotNull { el ->
                el.attr("data-sv").trim().takeIf { it.isNotBlank() }
                    ?: Regex("""loadEpisode\(\s*(\d+)""").find(el.attr("onclick"))?.groupValues?.getOrNull(1)
            }
            .distinct()
            .ifEmpty { listOf("8", "7", "10", "14") }

        val escapedMediaUrlRegex = Regex(
            """https?:\\?/\\?/(?:\\/|\\u0026|\\u003[dDfF]|\\u002[fF]|[^"'\s<>\\])+(?:\.m3u8|\.mp4)(?:\\/|\\u0026|\\u003[dDfF]|\\u002[fF]|[^"'\s<>\\])*""",
            RegexOption.IGNORE_CASE
        )

        // 3. Inspect site player scripts (direct.js / ssl.js / fix.js / movies.*.js) for AJAX playlist endpoints
        if (!foundLinks && !movieId.isNullOrBlank()) {
            val scriptUrls = document.select("script[src]")
                .map { resolveAgainst(it.attr("src"), pageOrigin) }
                .filter {
                    it.contains("direct.js") ||
                        it.contains("ssl.js") ||
                        it.contains("fix.js") ||
                        it.contains("movies.")
                }
                .distinct()

            val ajaxPaths = mutableSetOf<String>()
            val jqueryUrlRegex = Regex(
                """(?:\$\.ajax\([^)]{0,200}?url\s*:\s*|\$\.(?:get|getJSON|post)\(\s*|fetch\(\s*)["']([^"'\s+]+)["']""",
                RegexOption.IGNORE_CASE
            )

            for (jsUrl in scriptUrls) {
                runCatching {
                    val jsText = app.get(
                        jsUrl,
                        referer = effectivePageUrl,
                        headers = mapOf("User-Agent" to CHROME_UA)
                    ).text
                    Regex("""["'](/?ajax/[^"'?+\s]+)["']""").findAll(jsText).forEach { m ->
                        val p = m.groupValues[1]
                        ajaxPaths.add(if (p.startsWith("/")) p else "/$p")
                    }
                    jqueryUrlRegex.findAll(jsText).forEach { m ->
                        val rawPath = m.groupValues[1].trim()
                        val lower = rawPath.lowercase()
                        if (rawPath.startsWith("/") &&
                            !lower.endsWith(".js") &&
                            !lower.endsWith(".css") &&
                            !lower.endsWith(".ejs") &&
                            !isBlockedUrl(rawPath)
                        ) {
                            ajaxPaths.add(rawPath.substringBefore("?"))
                        }
                    }
                    escapedMediaUrlRegex.findAll(jsText).forEach { m ->
                        val candidate = unescapeUrl(m.value)
                            .replace("{id}", movieId)
                            .replace("\$id", movieId)
                        if (!candidate.contains("{") && !candidate.contains("$")) {
                            emitStream(candidate, name)
                        }
                    }
                }
            }

            // Direct endpoint observed in WebView log: /ajax/get_sources/<uuid>/<hash>?count=1&mobile=true
            val directSourcePaths = Regex("""/ajax/get_sources/[A-Za-z0-9_-]+/[a-zA-Z0-9]+(?:\?[^"'\s<>]*)?""")
                .findAll(document.html())
                .map { it.value }
                .distinct()
                .toList()

            for (dsPath in directSourcePaths) {
                val dsUrl = "$pageOrigin$dsPath"
                val body = runCatching {
                    app.get(
                        dsUrl,
                        referer = effectivePageUrl,
                        headers = mapOf(
                            "User-Agent" to CHROME_UA,
                            "Accept" to "application/json, text/javascript, */*; q=0.01",
                            "X-Requested-With" to "XMLHttpRequest"
                        )
                    ).text
                }.getOrNull() ?: continue

                val sources = extractPlaylistSources(body)
                for (srcItem in sources) {
                    emitStream(
                        rawUrl = srcItem.file,
                        label = "$name Direct",
                        qualityHint = srcItem.label,
                        forceProbe = true
                    )
                }
                if (foundLinks) break
            }

            if (ajaxPaths.isEmpty()) {
                ajaxPaths.addAll(
                    listOf(
                        "/ajax/get_sources",
                        "/ajax/movie_embed",
                        "/ajax/movie_sources",
                        "/ajax/v2_get_sources"
                    )
                )
            }

            val ajaxHeaders = buildMap {
                put("User-Agent", CHROME_UA)
                put("Accept", "application/json, text/javascript, */*; q=0.01")
                put("X-Requested-With", "XMLHttpRequest")
                if (!pageCookies.isNullOrBlank()) put("Cookie", pageCookies)
            }

            for (path in ajaxPaths.take(8)) {
                if (foundLinks) break
                val cleanPath = path.trimEnd('/')
                for (sv in serverIds) {
                    if (foundLinks) break
                    val endpoints = listOf(
                        "$pageOrigin$cleanPath/$movieId",
                        "$pageOrigin$cleanPath/$movieId/$sv",
                        "$pageOrigin$cleanPath?id=$movieId&sv=$sv",
                        "$pageOrigin$cleanPath?movie_id=$movieId&sv=$sv"
                    )
                    for (endpoint in endpoints) {
                        if (foundLinks) break
                        val body = runCatching {
                            app.get(
                                endpoint,
                                referer = effectivePageUrl,
                                headers = ajaxHeaders
                            ).text
                        }.getOrNull() ?: continue

                        // Primary parser: JSON {"playlist":[{"sources":[{"file":"...","type":"video/mp4","label":"720p"}]}]}
                        val sources = extractPlaylistSources(body)
                        for (src in sources) {
                            emitStream(
                                rawUrl = src.file,
                                label = "$name Server $sv",
                                qualityHint = src.label,
                                forceProbe = true
                            )
                        }

                        if (!foundLinks) {
                            escapedMediaUrlRegex.findAll(body).forEach { match ->
                                emitStream(match.value, "$name Server $sv")
                            }
                        }

                        if (!foundLinks) {
                            val embedCandidate = Regex("""embed_url["']?\s*:\s*["']([^"']+)["']""")
                                .find(body)?.groupValues?.getOrNull(1)
                                ?: Regex("""["]embed["]\s*:\s*["]([^"]+)["]""")
                                    .find(body)?.groupValues?.getOrNull(1)
                            embedCandidate?.let { embed ->
                                emitStream(embed, "$name Server $sv")
                            }
                        }
                    }
                }
            }
        }

        // 4. WebViewResolver fallback: intercepts JWPlayer HLS request (e.g. backup.cdnamz.me/playlists/.../*.m3u8?md5=...)
        if (!foundLinks) {
            val streamRegex = Regex(
                """^https?://(?!(?:[^/]*\.)?(?:tsyndicate|trafficdeposit|flixcdn|google|googletagmanager|yandex|facebook|cloudflareinsights|jwpcdn|doubleclick|exoclick|juicyads)\.)[^"'\s]+\.(?:m3u8|mp4)(?:\?[^"'\s]*)?$""",
                RegexOption.IGNORE_CASE
            )

            val resolved = app.get(
                effectivePageUrl,
                referer = "$pageOrigin/",
                interceptor = WebViewResolver(
                    interceptUrl = streamRegex,
                    useOkhttp = false,
                    timeout = 20_000L
                )
            )

            val interceptedUrl = resolved.url
            val wvCookies = resolved.cookies.takeIf { it.isNotEmpty() }
                ?.entries?.joinToString("; ") { "${it.key}=${it.value}" }
                ?: pageCookies

            if (interceptedUrl != effectivePageUrl && streamRegex.matches(interceptedUrl)) {
                emitStream(
                    rawUrl = interceptedUrl,
                    label = name,
                    refererUrl = "",
                    cookieHeader = wvCookies,
                    forceProbe = true
                )
            }
        }

        return foundLinks
    }
}
