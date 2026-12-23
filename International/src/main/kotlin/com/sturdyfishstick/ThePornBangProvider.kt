package com.sturdyfishstick

import android.util.Base64
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Element
import java.net.URLEncoder
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class ThePornBangProvider : MainAPI() {
    override var mainUrl = "https://www.thepornbang.com"
    override var name = "ThePornBang"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.NSFW)

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val okAppKey = "CBAFJIICABABABABA"
    private val okFields =
        "video.url_tiny,video.url_low,video.url_high,video.url_medium,video.url_quadhd,video.url_mobile,video.url_ultrahd,video.url_fullhd,"

    private val okQualityMap = listOf(
        "url_ultrahd" to ("2160p" to 2160),
        "url_quadhd" to ("1440p" to 1440),
        "url_fullhd" to ("1080p" to 1080),
        "url_high" to ("720p" to 720),
        "url_medium" to ("480p" to 480),
        "url_low" to ("360p" to 360),
        "url_tiny" to ("240p" to 240),
        "url_mobile" to ("144p" to 144)
    )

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

        val document = app.get(url, headers = mapOf("User-Agent" to userAgent)).document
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

        val document = app.get(searchUrl, headers = mapOf("User-Agent" to userAgent)).document
        return document.select("div.thumbs div.row.item")
            .mapNotNull { it.toSearchResult() }
            .distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url, headers = mapOf("User-Agent" to userAgent)).document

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

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length < 2 || clean.length % 2 != 0) return ByteArray(0)
        val data = ByteArray(clean.length / 2)
        var i = 0
        while (i < clean.length) {
            val hi = Character.digit(clean[i], 16)
            val lo = Character.digit(clean[i + 1], 16)
            if (hi == -1 || lo == -1) return ByteArray(0)
            data[i / 2] = ((hi shl 4) + lo).toByte()
            i += 2
        }
        return data
    }

    private fun decryptSessionKey(b64Json: String, passphrase: String): String? {
        return try {
            val jsonStr = String(Base64.decode(b64Json, Base64.DEFAULT), Charsets.UTF_8)
            val obj = JSONObject(jsonStr)
            val cipherBytes = Base64.decode(obj.getString("ciphertext"), Base64.DEFAULT)
            val ivBytes = hexToBytes(obj.getString("iv"))
            val saltHex = obj.getString("salt")
            val iterations = obj.optInt("iterations", 999)
            if (ivBytes.size != 16) return null

            val saltCandidates = listOfNotNull(
                hexToBytes(saltHex).takeIf { it.isNotEmpty() },
                saltHex.toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
            )
            val algorithms = listOf(
                "PBKDF2WithHmacSHA512",
                "PBKDF2WithHmacSHA256",
                "PBKDF2WithHmacSHA1"
            )
            val keySizes = listOf(256, 128)
            val passChars = passphrase.toCharArray()

            for (algo in algorithms) {
                for (saltBytes in saltCandidates) {
                    for (keySize in keySizes) {
                        try {
                            val factory = SecretKeyFactory.getInstance(algo)
                            val spec = PBEKeySpec(passChars, saltBytes, iterations, keySize)
                            val keyBytes = factory.generateSecret(spec).encoded
                            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                            cipher.init(
                                Cipher.DECRYPT_MODE,
                                SecretKeySpec(keyBytes, "AES"),
                                IvParameterSpec(ivBytes)
                            )
                            val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                                .trim()
                                .trim('"')
                            if (plain.length in 10..200 && plain.all { it.code in 33..126 }) {
                                return plain
                            }
                        } catch (_: Throwable) {
                            // Try next hash / salt encoding / key size
                        }
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun parseOkRuStreams(
        jsonText: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val trimmed = jsonText.trim()
        val videoObjects = mutableListOf<JSONObject>()

        try {
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { videoObjects.add(it) }
                    }
                }
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    if (obj.has("error_code")) return false
                    val videosArr = obj.optJSONArray("videos")
                    if (videosArr != null) {
                        for (i in 0 until videosArr.length()) {
                            videosArr.optJSONObject(i)?.let { videoObjects.add(it) }
                        }
                    } else {
                        videoObjects.add(obj)
                    }
                }
                else -> return false
            }
        } catch (_: Throwable) {
            return false
        }

        val validObjects = videoObjects.filter { obj ->
            okQualityMap.any { (field, _) ->
                !obj.isNull(field) && obj.optString(field, "").trim().startsWith("http")
            }
        }
        if (validObjects.isEmpty()) return false

        val okHeaders = mapOf(
            "User-Agent" to userAgent,
            "Accept" to "*/*"
        )
        val seenUrls = mutableSetOf<String>()
        val multiServer = validObjects.size > 1
        var emitted = false

        validObjects.forEachIndexed { index, obj ->
            okQualityMap.forEach { (field, meta) ->
                if (!obj.isNull(field)) {
                    val streamUrl = obj.optString(field, "").trim()
                    if (streamUrl.startsWith("http") && seenUrls.add(streamUrl)) {
                        val (label, qVal) = meta
                        val displayName = if (multiServer) {
                            "${this.name} S${index + 1} $label"
                        } else {
                            "${this.name} $label"
                        }
                        callback.invoke(
                            newExtractorLink(
                                source = this.name,
                                name = displayName,
                                url = streamUrl,
                                type = ExtractorLinkType.VIDEO
                            ) {
                                this.referer = "https://ok.ru/"
                                this.quality = qVal
                                this.headers = okHeaders
                            }
                        )
                        emitted = true
                    }
                }
            }
        }
        return emitted
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val response = app.get(
            data,
            headers = mapOf(
                "User-Agent" to userAgent,
                "Referer" to "$mainUrl/"
            )
        )
        val document = response.document
        val scriptData = document.select("script").joinToString("\n") { it.data() }

        // 1. Primary: generate_mp4() se session_key decrypt karke seedha OK.ru API call karein
        val genRegex = Regex(
            """generate_mp4\s*\(\s*['"]([^'"]+)['"]\s*,\s*['"]([^'"]+)['"]\s*,\s*['"]([^'"]+)['"](?:\s*,\s*['"]([^'"]*)['"])?\s*\)"""
        )
        val genMatch = genRegex.find(scriptData)
        if (genMatch != null) {
            val b64Payload = genMatch.groupValues[1]
            val passphrase = genMatch.groupValues[2]
            val vids = genMatch.groupValues[3].trim()
            val sessionKey = decryptSessionKey(b64Payload, passphrase)

            if (!sessionKey.isNullOrBlank() && vids.isNotBlank()) {
                val okUrl = buildString {
                    append("https://api.ok.ru/fb.do")
                    append("?application_key=").append(okAppKey)
                    append("&fields=").append(URLEncoder.encode(okFields, "UTF-8"))
                    append("&method=video.get")
                    append("&session_key=").append(URLEncoder.encode(sessionKey, "UTF-8"))
                    append("&vids=").append(vids)
                }
                try {
                    val okResponse = app.get(okUrl, headers = mapOf("User-Agent" to userAgent))
                    if (parseOkRuStreams(okResponse.text, callback)) {
                        return true
                    }
                } catch (_: Throwable) {
                    // Fallback below
                }
            }
        }

        // 2. Fallback: WebViewResolver se live api.ok.ru/fb.do call intercept karein
        try {
            val webResp = app.get(
                data,
                headers = mapOf(
                    "User-Agent" to userAgent,
                    "Referer" to "$mainUrl/"
                ),
                interceptor = WebViewResolver(Regex("""https?://api\.ok\.ru/fb\.do.*"""))
            )
            if (parseOkRuStreams(webResp.text, callback)) {
                return true
            }
        } catch (_: Throwable) {
            // Fallback below
        }

        // 3. Last fallback: flashvars direct MP4 links
        val cookieHeader = response.cookies.entries
            .joinToString("; ") { "${it.key}=${it.value}" }

        val streamHeaders = mutableMapOf(
            "User-Agent" to userAgent,
            "Origin" to mainUrl,
            "Accept" to "*/*",
            "Sec-Fetch-Dest" to "video",
            "Sec-Fetch-Mode" to "no-cors",
            "Sec-Fetch-Site" to "same-origin"
        )
        if (cookieHeader.isNotBlank()) {
            streamHeaders["Cookie"] = cookieHeader
        }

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
            val rnd = System.currentTimeMillis()
            streams.forEach { (_, qualityLabel, streamUrl) ->
                val sep = if (streamUrl.contains("?")) "&" else "?"
                val playUrl = "$streamUrl${sep}rnd=$rnd"

                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = "${this.name} ${qualityLabel}p",
                        url = playUrl,
                        type = ExtractorLinkType.VIDEO
                    ) {
                        this.referer = data
                        this.quality = getQualityFromName(qualityLabel)
                        this.headers = streamHeaders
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
                    this.headers = streamHeaders
                }
            )
            return true
        }

        return false
    }
}

