package com.sturdyfishstick

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI

object Extractor {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Infinix X6851) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val DIRECT_MEDIA_REGEX =
        Regex("""https?://[^\s"'<>\\)]+\.(?:mp4|mkv|webm|m3u8|mpd)(?:\?[^\s"'<>\\)]*)?""", RegexOption.IGNORE_CASE)

    private val JSON_D_REGEX =
        Regex("""var\s+D\s*=\s*(\{.*?\});""", setOf(RegexOption.DOT_MATCHES_ALL))

    private val VIEWER_DATA_REGEX =
        Regex("""window\.viewer_data\s*=\s*(\{.*?\});""", setOf(RegexOption.DOT_MATCHES_ALL))

    suspend fun extractAny(
        url: String,
        referer: String? = null,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {}
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return

        val host = runCatching { URI(cleanUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val headers = buildHeaders(referer ?: cleanUrl)

        when {
            host.contains("pixeldrain.") -> extractPixeldrain(cleanUrl, headers, callback)
            host.contains("gofile.") -> extractGoFile(cleanUrl, headers, callback)
            host.contains("buzzheavier.") -> extractBuzzheavier(cleanUrl, headers, callback)
            host.contains("vikingfile.") -> extractVikingFile(cleanUrl, headers, callback)
            host.contains("xcloud") -> extractXCloud(cleanUrl, headers, callback, subtitleCallback)
            host.contains("filepress.") || host.contains("filebee.") ->
                extractFilePress(cleanUrl, headers, callback, subtitleCallback)
            host.contains("dldokan.") -> extractDlDokan(cleanUrl, headers, callback, subtitleCallback)
            else -> extractGenericHtml(cleanUrl, headers, callback, subtitleCallback)
        }
    }

    // 1. DL Dokan CLI page (cli.html)
    private suspend fun extractDlDokan(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val res = app.get(url, headers = headers)
        val html = res.text
        val doc = Jsoup.parse(html, url)

        doc.select("a.download-btn-action[href], a.btn[href], a#mainDownloadBtn[href]").forEach { el ->
            val href = el.attr("abs:href").ifBlank { el.attr("href") }
            if (href.isBlank() || href.contains("t.me/")) return@forEach

            val label = el.text().trim().ifBlank { "DL Dokan" }
            when {
                href.contains("r2.dev") -> emitLink(callback, "DLDokan R2 Direct", href, url, Qualities.Unknown.value)
                href.contains("r2.cloudflarestorage.com") -> emitLink(callback, "DLDokan 1-Click", href, url, Qualities.Unknown.value)
                href.contains("buzzheavier.") -> extractBuzzheavier(href, headers, callback)
                href.contains("gofile.") -> extractGoFile(href, headers, callback)
                href.contains("vikingfile.") -> extractVikingFile(href, headers, callback)
                href.contains("pixeldrain.") -> extractPixeldrain(href, headers, callback)
                href.contains("xcloud") -> extractXCloud(href, headers, callback, subtitleCallback)
                else -> emitLink(callback, "DLDokan - $label", href, url, Qualities.Unknown.value)
            }
        }

        // Agar provider wrapper page par redirect hua ho to D object bhi check karo
        extractJsonDObject(html)?.let { d ->
            val provider = d.optString("label", "Mirror")
            val readyUrl = d.optString("readyUrl")
            if (readyUrl.isNotBlank()) {
                emitLink(callback, provider, readyUrl, url, Qualities.Unknown.value)
            }
        }
    }

    // 2. Buzzheavier wrapper (buzz.html)
    private suspend fun extractBuzzheavier(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty()
        }
        if (readyUrl.isNotBlank()) {
            emitLink(callback, "Buzzheavier", readyUrl, url, Qualities.Unknown.value)
        }
    }

    // 3. GoFile wrapper (gofile.html)
    private suspend fun extractGoFile(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty()
        }
        val readyAlt = d?.optString("readyAlt").orEmpty()

        if (readyUrl.isNotBlank()) {
            val isDirect = readyUrl.contains("/download/") || d?.optString("readyKind") == "direct"
            emitLink(
                callback = callback,
                name = if (isDirect) "GoFile Direct" else "GoFile",
                url = readyUrl,
                referer = url,
                quality = Qualities.Unknown.value
            )
        }
        if (readyAlt.isNotBlank() && readyAlt != readyUrl) {
            emitLink(callback, "GoFile Page", readyAlt, url, Qualities.Unknown.value)
        }
    }

    // 4. VikingFile wrapper (Vid.html)
    private suspend fun extractVikingFile(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty()
        }
        if (readyUrl.isNotBlank()) {
            emitLink(callback, "VikingFile", readyUrl, url, Qualities.Unknown.value)
        }
    }

    // 5. Pixeldrain (pixel.html)
    private suspend fun extractPixeldrain(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        val match = VIEWER_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
        val fileId = match?.let {
            runCatching {
                JSONObject(it).optJSONObject("api_response")?.optString("id")
            }.getOrNull()
        }.orEmpty().ifBlank {
            url.substringAfterLast("/").substringBefore("?")
        }

        if (fileId.isNotBlank()) {
            val origin = URI(url).let { "${it.scheme}://${it.host}" }
            val apiUrl = "$origin/api/file/$fileId"
            emitLink(callback, "Pixeldrain", apiUrl, url, Qualities.Unknown.value)
        }
    }

    // 6. xCloud (xclous.html)
    private suspend fun extractXCloud(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val res = app.get(url, headers = headers)
        val html = res.text
        val doc = Jsoup.parse(html, url)

        val quality = when {
            html.contains("1080p", ignoreCase = true) -> Qualities.P1080.value
            html.contains("720p", ignoreCase = true) || html.contains("1280 x 720") -> Qualities.P720.value
            html.contains("480p", ignoreCase = true) -> Qualities.P480.value
            else -> Qualities.Unknown.value
        }

        doc.select("div.vd a[href]").forEach { a ->
            val href = a.attr("abs:href").ifBlank { a.attr("href") }
            val text = a.text().trim()
            if (href.isBlank()) return@forEach

            when {
                text.contains("Subtitle", ignoreCase = true) || href.contains("/subtitle_") -> {
                    subtitleCallback.invoke(SubtitleFile("English", href))
                }
                text.contains("Streaming", ignoreCase = true) || href.contains("/stream_") -> {
                    emitLink(callback, "xCloud Stream", href, url, quality, isM3u8 = href.contains(".m3u8"))
                }
                href.contains("token=") || text.contains("Direct Download", ignoreCase = true) -> {
                    emitLink(callback, "xCloud Direct", href, url, quality)
                }
            }
        }
    }

    // 7. FilePress / Filebee (new.html - SPA shell fallback)
    private suspend fun extractFilePress(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        extractDirectMedia(html, url, "FilePress", callback, subtitleCallback)
    }

    // 8. Generic fallback
    private suspend fun extractGenericHtml(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val html = app.get(url, headers = headers).text
        extractDirectMedia(html, url, "Mirror", callback, subtitleCallback)
    }

    private suspend fun extractDirectMedia(
        html: String,
        referer: String,
        label: String,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        DIRECT_MEDIA_REGEX.findAll(html).map { it.value }.distinct().forEach { mediaUrl ->
            val isHls = mediaUrl.contains(".m3u8", ignoreCase = true)
            emitLink(callback, label, mediaUrl, referer, Qualities.Unknown.value, isM3u8 = isHls)
        }
        Regex("""https?://[^\s"'<>\\)]+\.(?:srt|vtt)(?:\?[^\s"'<>\\)]*)?""", RegexOption.IGNORE_CASE)
            .findAll(html).map { it.value }.distinct().forEach { subUrl ->
                subtitleCallback.invoke(SubtitleFile("Sub", subUrl))
            }
    }

    private fun extractJsonDObject(html: String): JSONObject? {
        val raw = JSON_D_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    private suspend fun emitLink(
        callback: (ExtractorLink) -> Unit,
        name: String,
        url: String,
        referer: String,
        quality: Int,
        isM3u8: Boolean = false
    ) {
        val link = newExtractorLink(
            source = name,
            name = name,
            url = url,
            type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
        ) {
            this.referer = referer
            this.quality = quality
            this.headers = buildHeaders(referer)
        }
        callback.invoke(link)
    }

    private fun buildHeaders(referer: String): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Referer" to referer,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    )
}
