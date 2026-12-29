package com.sturdyfishstick

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

open class MlhbdExtractor : ExtractorApi() {
    override val name = "MLHBD"
    override val mainUrl = "https://mlhbd.sbs"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val ref = referer ?: "https://mlhbd.xyz/"
        val resp = app.get(url, referer = ref, allowRedirects = true)
        val html = resp.text
        val currentUrl = resp.url

        // 1. Direct R2 link extraction (down4.html style)
        if (extractDirectR2Link(html, currentUrl, "R2 Direct", callback)) return

        // 2. SimpleCloud / Gofile page (down5.html style)
        if (html.contains("window.fileData") || html.contains("start_transfer")) {
            if (extractFromSimpleCloud(html, currentUrl, "SimpleCloud", callback)) return
        }

        // 3. FastDokan page (mlhbd.sbs/d/...)
        if (html.contains("encodedDriveId") || html.contains("driveId")) {
            extractFromFastDokan(html, currentUrl, "FastDokan", callback)
            return
        }

        // 4. FilmSoo page (mlhbd.top/...) -> grab .filmsoo-dl-action links
        val doc = resp.document
        val sbsLinks: List<Pair<String, String>> = doc.select("div.filmsoo-dl-item").mapNotNull { item ->
            val q = item.selectFirst(".filmsoo-dl-quality strong")?.text()?.trim() ?: "HD"
            val rawHref = item.selectFirst("a.filmsoo-dl-action")?.attr("href")?.trim()
            val href: String? = when {
                rawHref.isNullOrBlank() -> null
                rawHref.startsWith("http") -> rawHref
                else -> runCatching { java.net.URI(currentUrl).resolve(rawHref).toString() }.getOrNull()
            }
            if (href != null) q to href else null
        }

        for ((q, sbsUrl) in sbsLinks) {
            runCatching<Unit> {
                val sbsResp = app.get(sbsUrl, referer = currentUrl, allowRedirects = true)
                val sbsHtml = sbsResp.text
                when {
                    sbsHtml.contains("encodedDriveId") || sbsHtml.contains("driveId") -> {
                        extractFromFastDokan(sbsHtml, sbsResp.url, q, callback)
                    }
                    sbsHtml.contains("window.fileData") -> {
                        extractFromSimpleCloud(sbsHtml, sbsResp.url, q, callback)
                    }
                    else -> {
                        extractDirectR2Link(sbsHtml, sbsResp.url, q, callback)
                    }
                }
            }
        }
    }

    /**
     * Handles down4.html (Direct R2 link + X-JDL-Grant header extraction)
     */
    private suspend fun extractDirectR2Link(
        html: String,
        refererUrl: String,
        label: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val unescaped = html
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("\\/", "/")

        val jdlToken = Regex("""var\s+t\s*=\s*"([^"]+)"""").find(unescaped)?.groupValues?.get(1)
        val headers = buildMap {
            put("Referer", refererUrl)
            if (!jdlToken.isNullOrBlank()) put("X-JDL-Grant", jdlToken)
        }

        val urlRegex = Regex(
            """(https?://[^\s"'<>\\]+\.(?:mkv|mp4|m3u8|webm)(?:\?[^\s"'<>\\]*)?)""",
            RegexOption.IGNORE_CASE
        )

        val links = urlRegex.findAll(unescaped).map { it.groupValues[1] }.distinct().toList()
        if (links.isEmpty()) return false

        links.forEach { videoUrl ->
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = "$name $label",
                    url = videoUrl,
                    type = if (videoUrl.contains(".m3u8", ignoreCase = true)) {
                        ExtractorLinkType.M3U8
                    } else {
                        ExtractorLinkType.VIDEO
                    }
                ) {
                    this.referer = refererUrl
                    this.headers = headers
                    this.quality = getQualityFromName(label)
                }
            )
        }
        return true
    }

    /**
     * Handles down5.html (SimpleCloud / Gofile cachedUrl or start_transfer POST)
     */
    private suspend fun extractFromSimpleCloud(
        html: String,
        pageUrl: String,
        label: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val cachedUrl = Regex("""cachedUrl\s*:\s*'([^']+)'""").find(html)?.groupValues?.get(1)
            ?.takeIf { it.startsWith("http") }

        if (cachedUrl != null) {
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = "$name Gofile $label",
                    url = cachedUrl,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = pageUrl
                    this.quality = getQualityFromName(label)
                }
            )
            return true
        }

        return runCatching {
            val body = "ajax_action=start_transfer&_=${System.currentTimeMillis()}"
                .toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaType())

            val postResp = app.post(
                pageUrl,
                headers = mapOf(
                    "Accept" to "application/json",
                    "X-Requested-With" to "XMLHttpRequest"
                ),
                requestBody = body,
                referer = pageUrl
            ).text.removePrefix("\uFEFF").trim()

            val json = JSONObject(postResp)
            val gofileUrl = json.optString("gofileUrl")
                .ifBlank { json.optString("workerUrl") }

            if (gofileUrl.startsWith("http")) {
                callback.invoke(
                    newExtractorLink(
                        source = name,
                        name = "$name SimpleCloud $label",
                        url = gofileUrl,
                        type = ExtractorLinkType.VIDEO
                    ) {
                        this.referer = pageUrl
                        this.quality = getQualityFromName(label)
                    }
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Handles FastDokan (mlhbd.sbs/d/...)
     */
    private suspend fun extractFromFastDokan(
        html: String,
        refererUrl: String,
        qualityLabel: String,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        val quality = getQualityFromName(qualityLabel)

        val encodedDriveId = Regex("""const\s+encodedDriveId\s*=\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
        val driveId = Regex("""const\s+driveId\s*=\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
        val apiKey = Regex("""const\s+apiKey\s*=\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
        val apiEndpoint = Regex("""const\s+apiEndpoint\s*=\s*"([^"]+)"""").find(html)?.groupValues?.get(1)

        // 1. Fast Download API
        if (!driveId.isNullOrBlank() && !apiKey.isNullOrBlank() && !apiEndpoint.isNullOrBlank()) {
            runCatching<Unit> {
                val jsonBody = JSONObject().put("drive_id", driveId).toString()
                    .toRequestBody("application/json".toMediaType())

                val apiResp = app.post(
                    apiEndpoint,
                    headers = mapOf(
                        "X-API-Key" to apiKey,
                        "Content-Type" to "application/json"
                    ),
                    requestBody = jsonBody,
                    referer = refererUrl
                ).text

                val obj = JSONObject(apiResp)
                val directUrl = obj.optString("download_url")
                    .ifBlank { obj.optJSONObject("data")?.optString("download_url").orEmpty() }

                if (directUrl.startsWith("http")) {
                    callback.invoke(
                        newExtractorLink(
                            source = name,
                            name = "$name Fast $qualityLabel",
                            url = directUrl,
                            type = ExtractorLinkType.VIDEO
                        ) {
                            this.referer = refererUrl
                            this.quality = quality
                        }
                    )
                    found = true
                }
            }
        }

        // 2. Direct R2 Player (dl.mlhbd.sbs/player.php/<encodedDriveId>)
        if (!encodedDriveId.isNullOrBlank()) {
            val playerUrl = "https://dl.mlhbd.sbs/player.php/$encodedDriveId"
            val playerHtml = runCatching { app.get(playerUrl, referer = refererUrl).text }.getOrDefault("")
            if (playerHtml.isNotBlank() && extractDirectR2Link(playerHtml, playerUrl, "R2 $qualityLabel", callback)) {
                found = true
            }
        }

        return found
    }
}

